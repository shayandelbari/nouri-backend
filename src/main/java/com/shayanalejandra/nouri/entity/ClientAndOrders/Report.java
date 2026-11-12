package com.shayanalejandra.nouri.entity.ClientAndOrders;

import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
import com.shayanalejandra.nouri.entity.Identity.BaseEntity;
import lombok.*;

@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@IgnoreExtraProperties
public class Report extends BaseEntity {
    private String clientId;
    private String restaurantId;
    private String transactionId;
    private ReportTypes category;
    private String description;
    private ReportStatus status;
    public enum ReportTypes{
        FOOD_QUALITY, FOOD_SAFETY, NO_SHOW, WRONG_ITEM, ABUSE, OTHER
    }

    public enum ReportStatus{
        OPEN, IN_REVIEW, RESOLVED, DISMISSED
    }
    private String resolvedByUid;
    private String resolutionNote;

    public void resolve(String adminUid, String note){
        this.resolvedByUid = adminUid;
        this.resolutionNote = note;
        this.status = ReportStatus.RESOLVED;
    }
   public void dismiss(String adminUid, String note){
       this.resolvedByUid = adminUid;
       this.resolutionNote = note;
       this.status = ReportStatus.DISMISSED;
   }
}
