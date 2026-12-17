package com.shayanalejandra.nouri.controller.storage;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.shayanalejandra.nouri.dto.image.ImageUploadResponse;
import com.shayanalejandra.nouri.security.CurrentUid;
import com.shayanalejandra.nouri.security.RestaurantOnboarding;
import com.shayanalejandra.nouri.service.storage.StorageService;

import lombok.RequiredArgsConstructor;

/**
 * Image uploads, step 1 of 2 (see StorageService): the app uploads the file here, gets its imagePath back,
 * then sends that path when it creates or updates the restaurant (logoPath) or a food item (imagePath).
 * See FoodItemController for what each Spring annotation does.
 */
@RestController
@RequestMapping("/api/images")
@RequiredArgsConstructor
public class ImageController {

    private final StorageService storageService;

    /**
     * 201 Created. multipart/form-data with one part named "file" (jpg, png or webp, max 5 MB).
     * @RestaurantOnboarding: a new restaurant uploads its logo before its profile exists.
     * 400 for a wrong type or empty file, 413 if bigger than 5 MB, 403 if not a restaurant account.
     */
    @RestaurantOnboarding
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImageUploadResponse> uploadImage(@CurrentUid String uid,
                                                           @RequestParam("file") MultipartFile file) {
        ImageUploadResponse uploaded = ImageUploadResponse.from(storageService.uploadImage(uid, file));
        //No GET for a single image (the URL is the way to read it), so 201 without a Location header
        return ResponseEntity.status(HttpStatus.CREATED).body(uploaded);
    }
}
