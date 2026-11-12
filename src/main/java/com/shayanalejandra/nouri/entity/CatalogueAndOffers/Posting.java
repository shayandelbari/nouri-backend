package com.shayanalejandra.nouri.entity.CatalogueAndOffers;

import com.google.cloud.firestore.annotation.Exclude;
import com.shayanalejandra.nouri.entity.SharedEnums.Allergen;
import com.shayanalejandra.nouri.entity.Identity.BaseEntity;
import com.shayanalejandra.nouri.entity.RestaurantSide.Branch;
import com.shayanalejandra.nouri.entity.RestaurantSide.Restaurant;
import lombok.*;
import com.google.cloud.firestore.annotation.IgnoreExtraProperties;

import java.security.Timestamp;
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
    private int maxPerOrder;
    private PostingStatus status;
    private Timestamp publishedAt;
    private Timestamp pickupStart;
    private Timestamp expiryDate; //(= pickup end)

   public enum PostingStatus{
       DRAFT, ACTIVE, SOLD_OUT, EXPIRED, CANCELLED
   }

   //-- copied at publish() --
    private String foodName;
    private String foodDescription;
    private String restaurantName;
    private String branchName;
    private String categoryId;
    private List<String> tagIds;
    private List<Allergen> allergens;
    private List<Allergen> mayContain;
    private Image image;
    private Location location;

    public void Publish(FoodItem food, Branch branch, Restaurant restaurant){
        //retrieving the attributes needed?
        //like
        this.foodName = food.getName();
    }

    public void cancel(){
        if (this.status != PostingStatus.CANCELLED){this.status = PostingStatus.CANCELLED;}
    }

    public void expire(){
        if (this.status != PostingStatus.EXPIRED){this.status = PostingStatus.EXPIRED;}
    }

    public void reserve(int qty){
        if (this.status == PostingStatus.DRAFT){this.status = PostingStatus.ACTIVE;}
        if(qty < maxPerOrder){ this.inventory -= qty;}
    }

    public void release(int qty){
        //not sure what this would do
    }

    @Exclude
    public boolean isAvailable(){
        return status == PostingStatus.ACTIVE;
    }

    //This needs to be a long too tho, cuz it can't return int
    @Exclude
    public long getDiscountPercent(){
        return ((this.originalPrice-this.price)/this.originalPrice) * 100;
    }

}
