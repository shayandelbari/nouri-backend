package com.shayanalejandra.nouri.entity.RestaurantSide;

import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.ZonedDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@IgnoreExtraProperties
public class SpecialHours{
    public String date;
    public boolean closed;
    public String startTime; //(HH:mm)
    public String endTime; //(HH:mm)
    public String reason;

    public boolean covers(ZonedDateTime time){
        //not sure what to do here
        return false;
    }
}
