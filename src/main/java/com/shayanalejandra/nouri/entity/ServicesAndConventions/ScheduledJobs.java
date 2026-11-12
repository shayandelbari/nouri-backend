package com.shayanalejandra.nouri.entity.ServicesAndConventions;

import com.shayanalejandra.nouri.entity.CatalogueAndOffers.Posting;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ScheduledJobs {
    public void expire(Posting posting){
        // expire postings past expiryDate
    }
    //mark NO_SHOW after pickupEnd
}
