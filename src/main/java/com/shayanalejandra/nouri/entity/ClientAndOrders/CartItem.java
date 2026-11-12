package com.shayanalejandra.nouri.entity.ClientAndOrders;

import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@IgnoreExtraProperties
public class CartItem{
    private String postingId;
    private int quantity;
}
