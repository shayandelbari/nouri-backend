package com.shayanalejandra.nouri.entity.RestaurantSide;

import com.shayanalejandra.nouri.entity.Identity.BaseEntity;
import com.shayanalejandra.nouri.entity.CatalogueAndOffers.Location;
import lombok.*;
import java.time.ZonedDateTime;
import java.util.List;
import com.google.cloud.firestore.annotation.IgnoreExtraProperties;

@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@IgnoreExtraProperties
public class Branch extends BaseEntity {
    private String restaurantId;
    private String restaurantName;
    private String name;
    private Location location;
    private String phone;
    private BranchStatus status;
    private List<WorkingHours> workingHours;
    private List<SpecialHours> specialHours;


    public enum BranchStatus{
        OPEN, TEMPORARILY_CLOSED, CLOSED
    }

    public boolean isOpenAt(ZonedDateTime time){
        //return this.workingHours.contains(time);
        return false;
    }



}
