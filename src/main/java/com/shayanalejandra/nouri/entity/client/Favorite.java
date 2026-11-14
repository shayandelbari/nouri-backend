package com.shayanalejandra.nouri.entity.client;

import com.shayanalejandra.nouri.entity.BaseEntity;

import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
import lombok.*;

@Data
@NoArgsConstructor
//Its own document in the subcollection clients/{uid}/favorites/{branchId}, created when the client taps favorite.
//All-args constructor is (branchId, restaurantId).
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@IgnoreExtraProperties
public class Favorite extends BaseEntity {
    //id = branchId
    private String branchId;
    private String restaurantId;
}
