package com.shayanalejandra.nouri.entity.order;

import com.shayanalejandra.nouri.entity.BaseEntity;

import com.google.cloud.Timestamp;
import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
import lombok.*;

import java.util.ArrayList;
import java.util.List;

@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@IgnoreExtraProperties
public class Transaction extends BaseEntity {
    private String clientId;
    private String restaurantId;
    private String branchId;
    private String restaurantName;//(copied)
    private String branchName; //(copied)
    private List<TransactionItem> items = new ArrayList<>();
    private String stripePaymentIntentId;
    private long subtotal; //(cents)
    private long gst;
    private long qst;
    private long platformFee;
    private long total;
    private TransactionStatus status;
    public enum TransactionStatus{
        PENDING_PAYMENT, PAID, PICKED_UP, CANCELLED, REFUNDED, NO_SHOW
    }
    private String pickupCode;
    private Timestamp pickupEnd; //unpaid: the latest pickup (posting expiry or closing time). Paid: paidAt + orders.pickup-window
    private long refundedAmount;
    private Timestamp paidAt;
    private Timestamp pickedUpAt; //when the pickup actually happened
    private Timestamp cancelledAt;
    private String cancellationReason;
}
