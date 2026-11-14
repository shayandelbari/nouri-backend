package com.shayanalejandra.nouri.entity.order;

import com.shayanalejandra.nouri.entity.BaseEntity;

import com.google.cloud.firestore.annotation.IgnoreExtraProperties;
import lombok.*;

import java.util.ArrayList;
import java.util.List;

@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@IgnoreExtraProperties
public class Cart extends BaseEntity {
    private String clientId;
    private String branchId;
    private List<CartItem> items = new ArrayList<>();
    private CartStatus status = CartStatus.ACTIVE;

    public enum CartStatus{
        ACTIVE, ABANDONED
    }
}
