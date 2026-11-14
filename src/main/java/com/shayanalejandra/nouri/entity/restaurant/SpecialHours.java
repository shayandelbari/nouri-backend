package com.shayanalejandra.nouri.entity.restaurant;

import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@IgnoreExtraProperties
public class SpecialHours{
    private String date; //(yyyy-MM-dd)
    private boolean closed;
    private String startTime; //(HH:mm)
    private String endTime; //(HH:mm)
    private String reason;
}
