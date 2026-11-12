package com.shayanalejandra.nouri.entity.ClientAndOrders;

import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
import com.shayanalejandra.nouri.entity.Identity.BaseEntity;
import lombok.*;

import java.util.List;

@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@IgnoreExtraProperties
public class Cart extends BaseEntity {
    private String clientId;
    private String branchId;
    private List<CartItem> items;
    private CartStatus status;

    public enum CartStatus{
        ACTIVE, ABANDONED
    }

    //Shoudnt these functions recieve a CartItem obj instead?
    public void addItem(String postingId, Integer qty){
        CartItem ci = new CartItem(postingId, qty);
        items.add(ci);
    }

    public void updateQuantity(String postingId, Integer qty){
        //wouldnt this do the same thing as addItem?
    }

    public void removeItem(String postingId){
        items.removeIf(ci -> ci.getPostingId().equals(postingId));
    }

    public void clear(){
        items.clear();
    }

    public void abandon(){
        if (status == CartStatus.ACTIVE){status = CartStatus.ABANDONED;}
    }

}
