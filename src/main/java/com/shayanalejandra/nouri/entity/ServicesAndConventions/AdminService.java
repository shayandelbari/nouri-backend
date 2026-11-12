package com.shayanalejandra.nouri.entity.ServicesAndConventions;

import com.shayanalejandra.nouri.entity.SharedEnums.RequestStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AdminService {
    public void approveRestaurant(String restaurantId){

    }
   public void rejectRestaurant(String restaurantId, String reason){

   }
   public void suspendRestaurant(String restaurantId, String reason){

   }
   public void suspendUser(String uid){

   }
  public void reviewCategoryRequest(String requestId, RequestStatus status, String finalName){

  }
  public void resolveReport(String reportId, String note){

  }
  public void hideReview(String reviewId){

  }
}
