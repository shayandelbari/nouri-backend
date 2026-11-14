package com.shayanalejandra.nouri.entity.shared;

import lombok.*;
import com.google.cloud.firestore.annotation.IgnoreExtraProperties;

@Data
@NoArgsConstructor
@AllArgsConstructor
@IgnoreExtraProperties
public class Location{
    private String address;
    private Double lat; //latitude
    private Double lng; //longitude
    private String geohash;
}
