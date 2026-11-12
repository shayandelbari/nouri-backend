package com.shayanalejandra.nouri.entity.ClientAndOrders;

import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
import com.shayanalejandra.nouri.entity.SharedEnums.Allergen;
import com.shayanalejandra.nouri.entity.CatalogueAndOffers.Location;
import com.shayanalejandra.nouri.entity.Identity.User;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.util.List;

@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@IgnoreExtraProperties
public class Client extends User {
    //id = User.id (uid)
    private String name;
    private String dob; //(yyyy-MM-dd)
    private String phone;
    private Location location;
    private boolean notifyFavorites;
    private List<Allergen> allergenFilter;
    private String stripeCustomerId;

}
