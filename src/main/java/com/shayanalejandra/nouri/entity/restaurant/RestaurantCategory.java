package com.shayanalejandra.nouri.entity.restaurant;

import com.shayanalejandra.nouri.entity.BaseEntity;

import lombok.*;
import com.google.cloud.firestore.annotation.IgnoreExtraProperties;

@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@IgnoreExtraProperties
public class RestaurantCategory extends BaseEntity {
    private String name;
    private boolean active = true;
}
