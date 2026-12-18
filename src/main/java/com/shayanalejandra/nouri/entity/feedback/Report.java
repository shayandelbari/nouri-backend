package com.shayanalejandra.nouri.entity.feedback;

import com.shayanalejandra.nouri.entity.BaseEntity;

import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
import lombok.*;

/**
 * A client's report about a picked-up order, i.e. about the branch it came from. Deidentified: it holds
 * no client id and no order id (an order leads to its client). See ReportRepository.idFor for the document id.
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@IgnoreExtraProperties
public class Report extends BaseEntity {
    private String restaurantId;
    private String branchId; //the branch of the reported order (copied from the transaction)
    //Fingerprint of (client, restaurant), see ReportRepository.idFor: tells reports from the same client apart
    //when counting towards FLAG_ABOVE, without saying who the client is
    private String reporterKey;
    private ReportTypes category;
    private String description;
    private ReportStatus status = ReportStatus.OPEN;

    //NO_SHOW is for restaurants (a client who didn't come): clients can't send it (ReportService.createReport)
    public enum ReportTypes{
        FOOD_QUALITY, FOOD_SAFETY, NO_SHOW, WRONG_ITEM, ABUSE, OTHER
    }

    //OPEN counts towards flagging the restaurant. RESOLVED: the restaurant has been suspended since
    public enum ReportStatus{
        OPEN, RESOLVED
    }
}
