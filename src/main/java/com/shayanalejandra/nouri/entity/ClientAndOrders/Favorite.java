package com.shayanalejandra.nouri.entity.ClientAndOrders;

import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
import com.shayanalejandra.nouri.entity.Identity.BaseEntity;
import lombok.*;

@Data
@NoArgsConstructor
//This one does need allargs even if embedded cuz admin creates a favorite in FavoriteService
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@IgnoreExtraProperties
public class Favorite extends BaseEntity {
    //id = branchId
    private String branchId;
    private String restaurantId;
}
