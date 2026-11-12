package com.shayanalejandra.nouri.entity.CatalogueAndOffers;

import lombok.*;
import com.google.cloud.firestore.annotation.IgnoreExtraProperties;

@Data
@NoArgsConstructor
@AllArgsConstructor
@IgnoreExtraProperties
public class Location{
    private String address;
    private Double lat;
    private Double ing;
    private String geohash;

    public double distanceTo(Location other){
       //isnt this with longitude and latitude? whats ing
        //Its a big ahh formula no?
        return 0.0;
    }
}
