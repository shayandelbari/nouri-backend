package com.shayanalejandra.nouri.service.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import com.google.cloud.storage.Blob;
import com.google.cloud.storage.BlobId;
import com.google.cloud.storage.BlobInfo;
import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageException;
import com.shayanalejandra.nouri.config.FirebaseProperties;
import com.shayanalejandra.nouri.entity.shared.Image;
import com.shayanalejandra.nouri.exception.BadRequestException;
import com.shayanalejandra.nouri.exception.ForbiddenException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.exception.StorageProviderException;

/** Unit tests for StorageService: Storage is a Mockito mock, so nothing reaches Cloud Storage. */
@ExtendWith(MockitoExtension.class)
class StorageServiceTest {

    private static final String UID = "restaurant-1";
    private static final String BUCKET = "test-bucket";
    private static final String MY_PATH = "images/restaurant-1/abc.png";

    //First bytes of each accepted type (the rest of a real file doesn't matter to the type check)
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0};
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0};
    private static final byte[] WEBP = {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'};

    @Mock
    private Storage storage;

    private StorageService storageService;

    @BeforeEach
    void setUp() {
        storageService = new StorageService(storage, new FirebaseProperties("unused", false, BUCKET));
    }

    // -- uploadImage --

    @Test
    void uploadImage_png_isSavedUnderTheCallersFolder_withATokenUrl() {
        Image image = storageService.uploadImage(UID, file(PNG, "image/png"));

        ArgumentCaptor<BlobInfo> saved = ArgumentCaptor.forClass(BlobInfo.class);
        verify(storage).create(saved.capture(), any(byte[].class));
        String token = saved.getValue().getMetadata().get("firebaseStorageDownloadTokens");

        assertThat(image.getStoragePath()).startsWith("images/restaurant-1/").endsWith(".png");
        assertThat(saved.getValue().getName()).isEqualTo(image.getStoragePath());
        assertThat(saved.getValue().getBucket()).isEqualTo(BUCKET);
        assertThat(saved.getValue().getContentType()).isEqualTo("image/png");
        assertThat(token).isNotBlank();
        //The path is encoded as one piece: its slashes become %2F
        assertThat(image.getUrl())
                .startsWith("https://firebasestorage.googleapis.com/v0/b/test-bucket/o/images%2Frestaurant-1%2F")
                .endsWith("?alt=media&token=" + token);
    }

    @Test
    void uploadImage_typeComesFromTheBytes_notFromWhatTheAppSays() {
        //Sent as "image/png" but it's really a JPEG: saved as .jpg / image/jpeg
        Image image = storageService.uploadImage(UID, file(JPEG, "image/png"));

        ArgumentCaptor<BlobInfo> saved = ArgumentCaptor.forClass(BlobInfo.class);
        verify(storage).create(saved.capture(), any(byte[].class));
        assertThat(image.getStoragePath()).endsWith(".jpg");
        assertThat(saved.getValue().getContentType()).isEqualTo("image/jpeg");
    }

    @Test
    void uploadImage_notAnImage_is400_andNothingIsSaved() {
        byte[] pdf = {'%', 'P', 'D', 'F', '-', '1'};

        assertThatThrownBy(() -> storageService.uploadImage(UID, file(pdf, "image/png")))
                .isInstanceOf(BadRequestException.class);
        verifyNoInteractions(storage);
    }

    @Test
    void uploadImage_empty_is400() {
        assertThatThrownBy(() -> storageService.uploadImage(UID, file(new byte[0], "image/png")))
                .isInstanceOf(BadRequestException.class);
        verifyNoInteractions(storage);
    }

    @Test
    void uploadImage_over5MB_is400() {
        byte[] big = new byte[(int) StorageService.MAX_IMAGE_BYTES + 1];
        System.arraycopy(PNG, 0, big, 0, PNG.length);

        assertThatThrownBy(() -> storageService.uploadImage(UID, file(big, "image/png")))
                .isInstanceOf(BadRequestException.class);
        verifyNoInteractions(storage);
    }

    @Test
    void uploadImage_storageDown_isStorageProviderException() {
        when(storage.create(any(BlobInfo.class), any(byte[].class))).thenThrow(new StorageException(503, "down"));

        assertThatThrownBy(() -> storageService.uploadImage(UID, file(PNG, "image/png")))
                .isInstanceOf(StorageProviderException.class);
    }

    @Test
    void detectType_acceptsJpegPngWebp_only() {
        assertThat(StorageService.detectType(JPEG)).isEqualTo(StorageService.ImageType.JPEG);
        assertThat(StorageService.detectType(PNG)).isEqualTo(StorageService.ImageType.PNG);
        assertThat(StorageService.detectType(WEBP)).isEqualTo(StorageService.ImageType.WEBP);
        assertThat(StorageService.detectType(new byte[]{'G', 'I', 'F', '8', '9', 'a'})).isNull();
        assertThat(StorageService.detectType(new byte[]{'R', 'I', 'F', 'F'})).isNull(); //too short to be a WEBP
    }

    // -- getOwnedImage --

    @Test
    void getOwnedImage_myUpload_returnsPathAndUrl() {
        Blob blob = mock(Blob.class);
        when(blob.getMetadata()).thenReturn(Map.of("firebaseStorageDownloadTokens", "tok-1"));
        when(storage.get(BlobId.of(BUCKET, MY_PATH))).thenReturn(blob);

        Image image = storageService.getOwnedImage(UID, MY_PATH);

        assertThat(image.getStoragePath()).isEqualTo(MY_PATH);
        assertThat(image.getUrl()).endsWith("images%2Frestaurant-1%2Fabc.png?alt=media&token=tok-1");
    }

    @Test
    void getOwnedImage_anotherAccountsUpload_is403_withoutAskingStorage() {
        assertThatThrownBy(() -> storageService.getOwnedImage(UID, "images/restaurant-2/abc.png"))
                .isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(storage);
    }

    @Test
    void getOwnedImage_pathOutsideTheImagesFolder_is403() {
        assertThatThrownBy(() -> storageService.getOwnedImage(UID, "restaurant-1/abc.png"))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void getOwnedImage_neverUploaded_is404() {
        when(storage.get(BlobId.of(BUCKET, MY_PATH))).thenReturn(null);

        assertThatThrownBy(() -> storageService.getOwnedImage(UID, MY_PATH)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void getOwnedImage_fileWithoutDownloadToken_is404() {
        //e.g. a file put in the bucket by hand, not through POST /api/images
        Blob blob = mock(Blob.class);
        when(blob.getMetadata()).thenReturn(null);
        when(storage.get(BlobId.of(BUCKET, MY_PATH))).thenReturn(blob);

        assertThatThrownBy(() -> storageService.getOwnedImage(UID, MY_PATH)).isInstanceOf(NotFoundException.class);
    }

    // -- deleteImage --

    @Test
    void deleteImage_myFile_isDeleted() {
        storageService.deleteImage(UID, MY_PATH);

        verify(storage).delete(BlobId.of(BUCKET, MY_PATH));
    }

    @Test
    void deleteImage_fileOutsideMyFolder_isLeftAlone() {
        storageService.deleteImage(UID, "images/restaurant-2/abc.png");
        storageService.deleteImage(UID, "legacy/logo.png");

        verifyNoInteractions(storage);
    }

    @Test
    void deleteImage_storageDown_isOnlyLogged() {
        when(storage.delete(BlobId.of(BUCKET, MY_PATH))).thenThrow(new StorageException(503, "down"));

        assertThatCode(() -> storageService.deleteImage(UID, MY_PATH)).doesNotThrowAnyException();
    }

    /** Help function: an uploaded file with these bytes and this Content-Type */
    private static MockMultipartFile file(byte[] bytes, String contentType) {
        return new MockMultipartFile("file", "photo", contentType, bytes);
    }
}
