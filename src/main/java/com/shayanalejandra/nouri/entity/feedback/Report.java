package com.shayanalejandra.nouri.entity.feedback;

import com.shayanalejandra.nouri.entity.BaseEntity;

import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
import lombok.*;

/**
 * A client's report about a restaurant. Deidentified: it holds no client id and no order id
 * (an order leads to its client). See ReportRepository.idFor for the document id.
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@IgnoreExtraProperties
public class Report extends BaseEntity {
    private String restaurantId;
    private ReportTypes category;
    private String description;
    private ReportStatus status = ReportStatus.OPEN;

    public enum ReportTypes{
        FOOD_QUALITY, FOOD_SAFETY, NO_SHOW, WRONG_ITEM, ABUSE, OTHER
    }

    //OPEN counts towards flagging the restaurant. RESOLVED: the restaurant has been suspended since
    public enum ReportStatus{
        OPEN, RESOLVED
    }
}
