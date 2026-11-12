package com.shayanalejandra.nouri.entity.CatalogueAndOffers;

import com.shayanalejandra.nouri.entity.Identity.BaseEntity;
import lombok.*;
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@IgnoreExtraProperties
public class FoodCategory extends BaseEntity {
    public String name;
    public boolean active;
    public void Deactivate(){
        if(active){this.active = false;}
    }
}
