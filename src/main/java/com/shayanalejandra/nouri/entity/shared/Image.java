package com.shayanalejandra.nouri.entity.shared;

import lombok.*;
import com.google.cloud.firestore.annotation.IgnoreExtraProperties;

/**
 * An image stored in Firebase Cloud Storage (Restaurant.logo, FoodItem.image, copied into Posting.image).
 * Only StorageService creates these: after POST /api/images, then again when a restaurant attaches the path.
 * Firestore can't hold the file itself, so the document keeps where it is and how to show it.
 * @IgnoreExtraProperties: older documents still have alt/width/height, which are simply skipped.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@IgnoreExtraProperties
public class Image {
    private String storagePath; //path inside the bucket: images/{ownerUid}/{random id}.{jpg|png|webp}
    private String url;         //download URL the apps can show directly (carries the file's download token)
}
