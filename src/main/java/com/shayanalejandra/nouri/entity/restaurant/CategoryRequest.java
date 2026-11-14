package com.shayanalejandra.nouri.entity.restaurant;

import com.shayanalejandra.nouri.entity.BaseEntity;
import com.shayanalejandra.nouri.entity.shared.RequestStatus;

import lombok.*;
import com.google.cloud.firestore.annotation.IgnoreExtraProperties;

@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@IgnoreExtraProperties
public class CategoryRequest extends BaseEntity {
    private String restaurantId;
    private CategoryType type;
    private String proposedName;
    private String reason;
    private RequestStatus status = RequestStatus.PENDING;
    private String reviewedByUid;
    private String finalName;
    private String adminNote;
    private String resultId;

    public enum CategoryType{
        RESTAURANT_CATEGORY, FOOD_CATEGORY, FOOD_TAG
    }
}
