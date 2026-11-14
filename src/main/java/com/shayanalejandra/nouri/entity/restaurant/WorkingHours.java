package com.shayanalejandra.nouri.entity.restaurant;

import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
import lombok.*;
import java.time.DayOfWeek;

@Data
@NoArgsConstructor
@AllArgsConstructor
@IgnoreExtraProperties
public class WorkingHours{
    // Times/dates are Strings because Firestore can't store LocalTime/LocalDate.
    // Convert them to java.time in the service/DTO layer (read in America/Montreal).

    private DayOfWeek dayOfWeek;
    private String startTime; //HH:mm
    private String endTime; //(HH:mm, < start = past midnight)
    private String validStartDate; //(yyyy-MM-dd)
    private String validEndDate; //(yyyy-MM-dd)
}
