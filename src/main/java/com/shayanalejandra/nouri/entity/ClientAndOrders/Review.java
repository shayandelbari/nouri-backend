package com.shayanalejandra.nouri.entity.ClientAndOrders;

import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
import com.shayanalejandra.nouri.entity.Identity.BaseEntity;
import lombok.*;

@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@IgnoreExtraProperties
public class Review extends BaseEntity {
    //id = transactionId (one review per transaction)
    private String transactionId;
    private String clientId;
    private String restaurantId;
    private String branchId;
    private String label;
    private String description;
    private int score; //1-5
    private ReviewStatus status;
    public enum ReviewStatus{
        VISIBLE, HIDDEN
    }
    private String reply;

    public void setScore(int value) {
        if (value < 1 || value > 5) {
            throw new IllegalArgumentException(
                    "Score " + value + " is out of range. Must be between 1 - 5"
            );
        }
        this.score = value;
    }

    public void hide(){
        if(this.status != ReviewStatus.HIDDEN)this.status = ReviewStatus.HIDDEN;
    }

    public void addReply(String text){
        this.reply = text;
    }
}

