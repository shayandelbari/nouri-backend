package com.shayanalejandra.nouri.entity.ClientAndOrders;

import com.google.cloud.Timestamp;
import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
import com.shayanalejandra.nouri.entity.Identity.BaseEntity;
import lombok.*;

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
    private List<TransactionItem> items;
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
    //Wouldnt pickUpAt and pickupEnd be the same thing?
    private String pickupCode;
    private Timestamp pickupStart;
    private Timestamp pickupEnd;
    private long refundedAmount;
    private Timestamp paidAt;
    private Timestamp pickedUpAt;
    private Timestamp cancelledAt;
    private String cancellationReason;

    public void markPaid(String paymentIntentId){
        //if (this.status == TransactionStatus.PENDING_PAYMENT){
            this.status = TransactionStatus.PAID;
        //}
        //set timestamp here pickedUpAt
        pickedUpAt = Timestamp.now();
    }
    public boolean confirmPickup(String code){
        pickedUpAt =  Timestamp.now();
        return this.status == TransactionStatus.PICKED_UP;
    }

   public void cancel(String reason){
       this.status = TransactionStatus.CANCELLED;
       this.cancellationReason = reason;
       cancelledAt = Timestamp.now();
   }
   public void refund(Long amount){
       this.status = TransactionStatus.REFUNDED;
       this.refundedAmount = amount;

   }
   public void markNoShow(){
       this.status = TransactionStatus.NO_SHOW;
   }
}
