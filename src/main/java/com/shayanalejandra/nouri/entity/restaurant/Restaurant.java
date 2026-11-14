package com.shayanalejandra.nouri.entity.restaurant;

import com.shayanalejandra.nouri.entity.BaseEntity;
import com.shayanalejandra.nouri.entity.shared.Image;

import lombok.*;
import com.google.cloud.firestore.annotation.IgnoreExtraProperties;

@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@IgnoreExtraProperties
public class Restaurant extends BaseEntity {
    //id = owner's User.id (uid): saved as restaurants/{uid}. Not a subclass of User
    //(User.status and Restaurant.status clashed, which broke the build)
    private String name;
    private String phone;
    //private String email; not needed: the login email is on the User document (same uid)
    private Image image; //So different to c#, we don't need to specify ? cuz its null by default
    //some developers like to add the @Nullable annotation to make this difference
    private String categoryId;
    private RestaurantStatus status = RestaurantStatus.PENDING;
    private String statusReason;

    //Add both when payments are built:
    //private String stripeAccountId; the restaurant's Stripe Connect account, used to pay restaurants their share
    //private boolean payoutsEnabled; true once Stripe confirms that account can receive payouts

    public enum RestaurantStatus{
        PENDING, APPROVED, REJECTED, SUSPENDED
    }

}
