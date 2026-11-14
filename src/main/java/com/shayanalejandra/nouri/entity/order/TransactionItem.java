package com.shayanalejandra.nouri.entity.order;

import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@IgnoreExtraProperties
public class TransactionItem{
    private String postingId;
    private String foodItemId;
    private String itemName;
    private long unitPrice; //cents
    private long originalPrice; //cents
    private int quantity;
}
