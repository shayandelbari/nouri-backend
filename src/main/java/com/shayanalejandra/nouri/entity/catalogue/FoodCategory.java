package com.shayanalejandra.nouri.entity.catalogue;

import com.shayanalejandra.nouri.entity.BaseEntity;

import lombok.*;
import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@IgnoreExtraProperties
public class FoodCategory extends BaseEntity {
    private String name;
    private boolean active = true;
}
