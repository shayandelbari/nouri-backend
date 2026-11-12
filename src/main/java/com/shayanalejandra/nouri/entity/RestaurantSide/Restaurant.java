package com.shayanalejandra.nouri.entity.RestaurantSide;

import com.shayanalejandra.nouri.entity.Identity.User;
import com.shayanalejandra.nouri.entity.CatalogueAndOffers.Image;
import lombok.*;
import com.google.cloud.firestore.annotation.IgnoreExtraProperties;

@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@IgnoreExtraProperties
public class Restaurant extends User {
    //id = owner's User.id (uid)
    private String name;
    private String neq;
    private String phone;
    //private String email; Already has email by being a user
    private Image img; //So different to c#, we don't need to specify ? cuz its null by default
    //some developers like to add the @Nullable annotation to make this difference
    private String categoryId;
    private RestaurantStatus status;
    private String statusReason;

    //private String? stripeAccountId -> not sure what this is

    private boolean payoutsEnabled;

    public enum RestaurantStatus{
        PENDING, APPROVED, REJECTED, SUSPENDED
    }

    public void Approve(){
        status = RestaurantStatus.APPROVED;
    }
   public void Reject(String reason){
       this.statusReason = reason;
       status = RestaurantStatus.REJECTED;
   }
   public void Suspend(String reason){
        this.statusReason = reason;
        status = RestaurantStatus.SUSPENDED;
   }
  public boolean canPublish(){
      return status == RestaurantStatus.APPROVED;
  }

}
