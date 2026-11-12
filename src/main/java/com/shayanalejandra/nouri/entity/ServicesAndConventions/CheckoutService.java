package com.shayanalejandra.nouri.entity.ServicesAndConventions;

import com.shayanalejandra.nouri.entity.ClientAndOrders.Cart;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CheckoutService {
    public void checkout(Cart cart){
        //transaction — one Firestore transaction:

    }

    //+ reserve inventory
    //+ create Transaction
    // + clear cart
}
