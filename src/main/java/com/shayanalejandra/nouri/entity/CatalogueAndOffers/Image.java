package com.shayanalejandra.nouri.entity.CatalogueAndOffers;

import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@IgnoreExtraProperties
public class Image{
    public String storagePath; //firebase link storage path
    public String alt;
    public int width;
    public int height;
}
