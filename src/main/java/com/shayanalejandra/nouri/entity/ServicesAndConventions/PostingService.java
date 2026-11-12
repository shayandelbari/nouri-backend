package com.shayanalejandra.nouri.entity.ServicesAndConventions;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PostingService {
    public void publish(String postingId){
        //— loads FoodItem, Branch, Restaurant
    }
    public void getActivePostings(String branchId){

    }
    //public void search(filters, Location near){ not sure what filters would be}
}
