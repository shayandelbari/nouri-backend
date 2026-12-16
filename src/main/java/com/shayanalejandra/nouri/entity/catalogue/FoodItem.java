package com.shayanalejandra.nouri.entity.catalogue;

import com.shayanalejandra.nouri.entity.BaseEntity;
import com.shayanalejandra.nouri.entity.shared.Allergen;
import com.shayanalejandra.nouri.entity.shared.Image;

import lombok.*;
import java.util.ArrayList;
import java.util.List;
import com.google.cloud.firestore.annotation.IgnoreExtraProperties;

@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@IgnoreExtraProperties
public class FoodItem extends BaseEntity {
    private String restaurantId;
    private String name;
    private String description;
    private String categoryId;
    private List<String> tagIds = new ArrayList<>();
    private List<Allergen> allergens = new ArrayList<>();
    private List<Allergen> mayContain = new ArrayList<>();
    private Image image; //Required for new and updated items (FoodItemRequest.imagePath). Older ones may have none (null)
    private long regularPrice; //(cents)
    private boolean archived;

}
