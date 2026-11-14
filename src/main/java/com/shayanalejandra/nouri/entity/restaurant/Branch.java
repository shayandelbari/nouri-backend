package com.shayanalejandra.nouri.entity.restaurant;

import com.shayanalejandra.nouri.entity.BaseEntity;
import com.shayanalejandra.nouri.entity.shared.Location;

import lombok.*;
import java.util.ArrayList;
import java.util.List;
import com.google.cloud.firestore.annotation.IgnoreExtraProperties;

@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@IgnoreExtraProperties
public class Branch extends BaseEntity {
    private String restaurantId;
    private String restaurantName;
    private String name;
    private Location location;
    private String phone;
    private BranchStatus status = BranchStatus.OPEN;
    private List<WorkingHours> workingHours = new ArrayList<>();
    private List<SpecialHours> specialHours = new ArrayList<>();

    public enum BranchStatus{
        OPEN, TEMPORARILY_CLOSED, CLOSED
    }

}
