package com.shayanalejandra.nouri.entity.ServicesAndConventions;

import com.shayanalejandra.nouri.entity.ClientAndOrders.Cart;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CartService {
    public void getActiveCart(String clientId, String branchId){

    }
    public void getSubtotal(Cart cart){
        //— reads live posting prices
    }
}
