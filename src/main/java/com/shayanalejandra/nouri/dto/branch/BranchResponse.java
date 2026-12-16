package com.shayanalejandra.nouri.dto.branch;

import java.util.List;

import com.shayanalejandra.nouri.entity.restaurant.Branch;
import com.shayanalejandra.nouri.entity.restaurant.SpecialHours;
import com.shayanalejandra.nouri.entity.restaurant.WorkingHours;
import com.shayanalejandra.nouri.entity.shared.Location;

/** A branch with its hours. The hours are embedded values, returned as stored ("HH:mm", "yyyy-MM-dd"). */
public record BranchResponse(
        String id,
        String restaurantId,
        String restaurantName,
        String name,
        Location location,
        String phone,
        Branch.BranchStatus status,
        List<WorkingHours> workingHours,
        List<SpecialHours> specialHours
) {
    public static BranchResponse from(Branch branch) {
        return new BranchResponse(
                branch.getId(),
                branch.getRestaurantId(),
                branch.getRestaurantName(),
                branch.getName(),
                branch.getLocation(),
                branch.getPhone(),
                branch.getStatus(),
                branch.getWorkingHours(),
                branch.getSpecialHours());
    }
}
