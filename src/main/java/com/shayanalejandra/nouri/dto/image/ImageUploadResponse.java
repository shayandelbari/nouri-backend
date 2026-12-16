package com.shayanalejandra.nouri.dto.image;

import com.shayanalejandra.nouri.entity.shared.Image;

/**
 * Answer of POST /api/images. The app sends imagePath back in the restaurant (logoPath)
 * or food item (imagePath) request; url can be shown right away as a preview.
 */
public record ImageUploadResponse(
        String imagePath,
        String url
) {
    public static ImageUploadResponse from(Image image) {
        return new ImageUploadResponse(image.getStoragePath(), image.getUrl());
    }
}
