package com.shayanalejandra.nouri.entity.shared;

import lombok.*;
import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
@Data
@NoArgsConstructor
@AllArgsConstructor
@IgnoreExtraProperties
public class Image{
    private String storagePath; //firebase link storage path
    private String alt;
    private int width;
    private int height;
}
