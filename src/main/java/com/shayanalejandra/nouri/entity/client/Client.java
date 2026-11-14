package com.shayanalejandra.nouri.entity.client;

import com.shayanalejandra.nouri.entity.BaseEntity;
import com.shayanalejandra.nouri.entity.shared.Allergen;
import com.shayanalejandra.nouri.entity.shared.Location;

import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.util.ArrayList;
import java.util.List;

@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@IgnoreExtraProperties
public class Client extends BaseEntity {
    //id = User.id (uid): saved as clients/{uid}, same ID as users/{uid}. Not a subclass of User,
    //so the account fields (email, role, status) aren't copied into every profile
    private String name;
    private String dob; //(yyyy-MM-dd)
    private String phone;
    private Location location;
    private boolean notifyFavorites;
    private List<Allergen> allergenFilter = new ArrayList<>();
    private String stripeCustomerId;

}
