package com.shayanalejandra.nouri.entity.RestaurantSide;

import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
import lombok.*;
import java.time.DayOfWeek;
import java.time.ZonedDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@IgnoreExtraProperties
public class WorkingHours{

    public DayOfWeek dayOfWeek;
    public String startTime; //HH:mm
    public String endTime; //(HH:mm, < start = past midnight)
    public String validStartDate; //(yyyy-MM-dd)
    public String validEndDate; //(yyyy-MM-dd)(yyyy-MM-dd)s

    public boolean covers(ZonedDateTime time){
        //not sure what to do here
        return false;
    }
}
