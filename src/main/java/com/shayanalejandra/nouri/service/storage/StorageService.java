package com.shayanalejandra.nouri.service.storage;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.google.cloud.storage.Blob;
import com.google.cloud.storage.BlobId;
import com.google.cloud.storage.BlobInfo;
import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageException;
import com.shayanalejandra.nouri.config.FirebaseProperties;
import com.shayanalejandra.nouri.entity.shared.Image;
import com.shayanalejandra.nouri.exception.BadRequestException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.exception.StorageProviderException;
import com.shayanalejandra.nouri.security.Ownership;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * The only class that talks to Firebase Cloud Storage (uploaded image files).
 * Same idea as PaymentService for Stripe: RestaurantService and FoodItemService decide when an image is
 * attached or replaced, and call these methods. Every StorageException becomes a StorageProviderException (502).
 *
 * How an image gets onto a restaurant or food item (two calls, so the JSON requests stay JSON):
 *   1. POST /api/images (multipart) -> uploadImage: checks the file, saves it under images/{uid}/, returns its path
 *   2. POST/PUT the restaurant or food item with that path -> getOwnedImage: the file must exist and be the caller's
 *
 * Download token: Firebase's own way to share a file. A random token is saved in the file's metadata
 * (firebaseStorageDownloadTokens), and the URL that carries it can be shown by the apps without signing in.
 * The bucket itself can stay closed to everyone else in the Storage rules: the backend uploads with the Admin key.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StorageService {

    /** Biggest accepted image. Spring refuses bigger uploads first (spring.servlet.multipart.max-file-size). */
    static final long MAX_IMAGE_BYTES = 5 * 1024 * 1024;

    //Metadata key that Firebase reads to build download URLs
    private static final String DOWNLOAD_TOKEN_KEY = "firebaseStorageDownloadTokens";
    //Every uploaded image lives under images/{uid}/, so the owner can be read back from the path
    private static final String IMAGES_FOLDER = "images/";

    //Cloud Storage client, created in FirebaseConfig
    private final Storage storage;
    //Holds the bucket name (firebase.storage-bucket)
    private final FirebaseProperties firebaseProperties;

    /** The image types we accept, with how each one starts (its "magic bytes") and the extension it's saved with. */
    enum ImageType {
        JPEG("image/jpeg", "jpg"),
        PNG("image/png", "png"),
        WEBP("image/webp", "webp");

        final String contentType;
        final String extension;

        ImageType(String contentType, String extension) {
            this.contentType = contentType;
            this.extension = extension;
        }
    }

    /**
     * Saves an uploaded image as images/{uid}/{random id}.{ext} and returns its path and URL.
     * The type is read from the file's first bytes, not from its name or the Content-Type the app sent,
     * so a renamed PDF or script is refused. 400 if the file is empty, too big or not a jpg/png/webp.
     */
    public Image uploadImage(String uid, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("The image file is empty");
        }
        if (file.getSize() > MAX_IMAGE_BYTES) {
            throw new BadRequestException("The image is too big (max 5 MB)");
        }

        byte[] bytes = readBytes(file);
        ImageType type = detectType(bytes);
        if (type == null) {
            throw new BadRequestException("Only JPG, PNG or WEBP images are accepted");
        }

        //Random file name: two uploads never overwrite each other, and paths can't be guessed
        String path = IMAGES_FOLDER + uid + "/" + UUID.randomUUID() + "." + type.extension;
        String token = UUID.randomUUID().toString();
        BlobInfo info = BlobInfo.newBuilder(BlobId.of(bucket(), path))
                .setContentType(type.contentType)
                .setMetadata(Map.of(DOWNLOAD_TOKEN_KEY, token))
                .build();

        try {
            storage.create(info, bytes);
        } catch (StorageException e) {
            throw new StorageProviderException("Could not upload image " + path, e);
        }
        log.info("Image {} uploaded by {} ({} bytes)", path, uid, bytes.length);
        return new Image(path, downloadUrl(path, token));
    }

    /**
     * The image at this path, if it's the caller's: what gets saved on a restaurant or food item.
     * 403 if the path is in another account's folder (nobody can reuse someone else's upload),
     * 404 if no such file was uploaded (or it wasn't uploaded through POST /api/images).
     */
    public Image getOwnedImage(String uid, String imagePath) {
        Ownership.requireRestaurant(ownerOf(imagePath), uid, "image");

        Blob blob;
        try {
            //get() returns null when the file doesn't exist
            blob = storage.get(BlobId.of(bucket(), imagePath));
        } catch (StorageException e) {
            throw new StorageProviderException("Could not read image " + imagePath, e);
        }

        String token = blob == null || blob.getMetadata() == null ? null : blob.getMetadata().get(DOWNLOAD_TOKEN_KEY);
        if (token == null) {
            throw new NotFoundException("Image not found. Upload it first with POST /api/images");
        }
        //Firebase allows several tokens separated by commas; any one of them works
        return new Image(imagePath, downloadUrl(imagePath, token.split(",")[0]));
    }

    /**
     * Deletes a replaced or no longer used image. Best effort: it runs after the new data is saved,
     * so a failure here is only logged (the file stays, unused) and never fails the request.
     * Only files in the caller's own folder are deleted: older documents may hold paths we didn't create.
     */
    public void deleteImage(String uid, String imagePath) {
        if (imagePath == null || !uid.equals(ownerOf(imagePath))) {
            return;
        }
        try {
            //delete() returns false if the file was already gone, which is fine
            storage.delete(BlobId.of(bucket(), imagePath));
            log.info("Image {} deleted", imagePath);
        } catch (StorageException e) {
            log.warn("Could not delete image {}, it stays unused in the bucket", imagePath, e);
        }
    }

    /** Which type the file really is, from its first bytes. null for anything else. */
    static ImageType detectType(byte[] bytes) {
        //JPEG: FF D8 FF
        if (startsWith(bytes, 0, 0xFF, 0xD8, 0xFF)) {
            return ImageType.JPEG;
        }
        //PNG: 89 'P' 'N' 'G' \r \n 1A \n
        if (startsWith(bytes, 0, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) {
            return ImageType.PNG;
        }
        //WEBP: "RIFF", 4 bytes of size, then "WEBP"
        if (startsWith(bytes, 0, 'R', 'I', 'F', 'F') && startsWith(bytes, 8, 'W', 'E', 'B', 'P')) {
            return ImageType.WEBP;
        }
        return null;
    }

    /** Help function: true if bytes has these values starting at offset. */
    private static boolean startsWith(byte[] bytes, int offset, int... expected) {
        if (bytes.length < offset + expected.length) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            //& 0xFF: Java bytes are signed (-128..127), the expected values are written 0..255
            if ((bytes[offset + i] & 0xFF) != expected[i]) {
                return false;
            }
        }
        return true;
    }

    /** Help function: the uid folder of images/{uid}/..., or null if the path isn't in that shape. */
    private static String ownerOf(String imagePath) {
        if (imagePath == null || !imagePath.startsWith(IMAGES_FOLDER)) {
            return null;
        }
        String rest = imagePath.substring(IMAGES_FOLDER.length());
        int slash = rest.indexOf('/');
        return slash > 0 ? rest.substring(0, slash) : null;
    }

    /**
     * Help function: the Firebase download URL. The path is URL-encoded as one piece
     * (its "/" become %2F), which is how Firebase expects it.
     */
    private String downloadUrl(String path, String token) {
        return "https://firebasestorage.googleapis.com/v0/b/" + bucket() + "/o/"
                + URLEncoder.encode(path, StandardCharsets.UTF_8) + "?alt=media&token=" + token;
    }

    /** Help function: the bucket name, or a 502 if it was never configured. */
    private String bucket() {
        String bucket = firebaseProperties.storageBucket();
        if (bucket == null || bucket.isBlank()) {
            throw new StorageProviderException("firebase.storage-bucket is not set", null);
        }
        return bucket;
    }

    /** Help function: the uploaded file's content (at most 5 MB, checked before). */
    private static byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new BadRequestException("The image could not be read");
        }
    }
}
