package com.shayanalejandra.nouri.entity.RestaurantSide;

import com.shayanalejandra.nouri.entity.Identity.BaseEntity;
import lombok.*;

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
    private RequestStatus status;
    private String reviewedByUid;
    private String finalName;
    private String adminNote;
    private String resultId;

    public enum CategoryType{
        RESTAURANT_CATEGORY, FOOD_CATEGORY, FOOD_TAG
    }
    public enum RequestStatus{
        PENDING, APPROVED, REJECTED
    }


    //Honestly not sure what this do
    public void approve(String adminUid, String finalName){
        this.reviewedByUid = adminUid;
        this.finalName = finalName;
    }
    public void reject(String adminUid, String note){

    }
}
