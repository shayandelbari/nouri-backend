package com.shayanalejandra.nouri.entity.client;

import com.shayanalejandra.nouri.entity.BaseEntity;

import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
import lombok.*;

@Data
@NoArgsConstructor
//Its own document in the top-level collection favorites/{clientId}_{branchId}, created when the client taps favorite.
//The fixed id (see FavoriteRepository.idFor) means a client can favorite each branch only once.
//Top-level rather than under clients/{uid} so "who favorited this branch?" (notifyFavorites) is one simple query.
//All-args constructor is (clientId, branchId, restaurantId).
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@IgnoreExtraProperties
public class Favorite extends BaseEntity {
    //id = {clientId}_{branchId}
    private String clientId;
    private String branchId;
    private String restaurantId;
}
