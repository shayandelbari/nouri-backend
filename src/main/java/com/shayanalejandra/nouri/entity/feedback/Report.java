package com.shayanalejandra.nouri.entity.feedback;

import com.shayanalejandra.nouri.entity.BaseEntity;

import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
import lombok.*;

@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@IgnoreExtraProperties
public class Report extends BaseEntity {
    private String clientId; //kept when the client deletes its account (ClientService.deleteClientAccount): show the author as "Deleted user"
    private String restaurantId;
    private String transactionId;
    private ReportTypes category;
    private String description;
    private ReportStatus status = ReportStatus.OPEN;
    public enum ReportTypes{
        FOOD_QUALITY, FOOD_SAFETY, NO_SHOW, WRONG_ITEM, ABUSE, OTHER
    }

    public enum ReportStatus{
        OPEN, IN_REVIEW, RESOLVED, DISMISSED
    }
    private String resolvedByUid;
    private String resolutionNote;
}
