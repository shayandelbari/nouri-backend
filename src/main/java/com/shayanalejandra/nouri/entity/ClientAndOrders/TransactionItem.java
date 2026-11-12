package com.shayanalejandra.nouri.entity.ClientAndOrders;

import com.google.cloud.firestore.annotation.Exclude;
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

    @Exclude
    private long getLineTotal() {
        //not sure what this does
        return quantity * unitPrice;
    }
}
