package com.shayanalejandra.nouri.entity.catalogue;

import com.shayanalejandra.nouri.entity.BaseEntity;
import com.shayanalejandra.nouri.entity.shared.Allergen;
import com.shayanalejandra.nouri.entity.shared.Image;
import com.shayanalejandra.nouri.entity.shared.Location;

import lombok.*;
import com.google.cloud.firestore.annotation.IgnoreExtraProperties;

import com.google.cloud.Timestamp;
import java.util.ArrayList;
import java.util.List;

@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@IgnoreExtraProperties
public class Posting extends BaseEntity {
    private String foodItemId;
    private String branchId;
    private String restaurantId;
    private long originalPrice; //cents
    private long price;//cents
    private int inventory;
    private Integer maxPerOrder; //null = no limit
    private PostingStatus status = PostingStatus.DRAFT;
    private Timestamp publishedAt;
    private Timestamp expiryDate; //(= pickup end; pickup is open from publishedAt until this)

   public enum PostingStatus{
       DRAFT, ACTIVE, SOLD_OUT, EXPIRED, CANCELLED
   }

   //-- copied at publish() --
    private String foodName;
    private String foodDescription;
    private String restaurantName;
    private String branchName;
    private String categoryId;
    private List<String> tagIds = new ArrayList<>();
    private List<Allergen> allergens = new ArrayList<>();
    private List<Allergen> mayContain = new ArrayList<>();
    private Image image;
    private Location location;
}
