package com.shayanalejandra.nouri.entity.feedback;

import com.shayanalejandra.nouri.entity.BaseEntity;

import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
import lombok.*;

@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@IgnoreExtraProperties
public class Review extends BaseEntity {
    //id = transactionId (one review per transaction)
    private String transactionId;
    private String clientId; //kept when the client deletes its account (ClientService.deleteClientAccount): show the author as "Deleted user"
    private String restaurantId;
    private String branchId;
    private String label;
    private String description;
    private int score; //1-5, validated on the incoming request (DTO) with @Min/@Max, not with a setter:
    //Firestore calls setters when reading, so a setter that throws would break reading a bad document
    private ReviewStatus status = ReviewStatus.VISIBLE;
    public enum ReviewStatus{
        VISIBLE, HIDDEN
    }
    private String reply;
}
