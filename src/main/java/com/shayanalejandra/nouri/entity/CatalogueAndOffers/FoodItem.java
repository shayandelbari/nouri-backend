package com.shayanalejandra.nouri.entity.CatalogueAndOffers;

import com.shayanalejandra.nouri.entity.SharedEnums.Allergen;
import com.shayanalejandra.nouri.entity.Identity.BaseEntity;
import lombok.*;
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
    private List<String> tagIds;
    private List<Allergen> allergens;
    private List<Allergen> mayContain;
    private Image image;
    private long regularPrice; //(cents)
    private boolean archived;

}
