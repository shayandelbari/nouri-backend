package com.shayanalejandra.nouri.dto.cart;

import java.util.List;
import java.util.Map;

import com.google.cloud.Timestamp;
import com.shayanalejandra.nouri.entity.catalogue.Posting;
import com.shayanalejandra.nouri.entity.order.Cart;

/**
 * A cart with live prices. The cart document only stores posting ids and quantities,
 * so each line is filled from the posting as it is right now.
 * subtotal only counts lines that can still be bought (available = true).
 */
public record CartResponse(
        String id,
        String branchId,
        List<CartLine> items,
        long subtotal //cents
) {

    /** One line of the cart. available = false if the posting sold out, expired or was cancelled since it was added. */
    public record CartLine(
            String postingId,
            String foodName,
            long price, //cents, per unit
            int quantity,
            long lineTotal, //price * quantity
            boolean available
    ) {}

    /** postings: postingId -> Posting, loaded in one batch by the service (findAllByIds). */
    public static CartResponse from(Cart cart, Map<String, Posting> postings) {
        Timestamp now = Timestamp.now();

        List<CartLine> lines = cart.getItems().stream()
                .map(item -> {
                    Posting posting = postings.get(item.getPostingId());
                    if (posting == null) {
                        return new CartLine(item.getPostingId(), null, 0, item.getQuantity(), 0, false);
                    }
                    //Same rule as checkout: ACTIVE and expiry still in the future
                    boolean available = posting.getStatus() == Posting.PostingStatus.ACTIVE
                            && posting.getExpiryDate().compareTo(now) > 0;
                    return new CartLine(posting.getId(), posting.getFoodName(), posting.getPrice(),
                            item.getQuantity(), posting.getPrice() * item.getQuantity(), available);
                })
                .toList();

        //mapToLong + sum: adds up the lineTotal of every available line
        long subtotal = lines.stream()
                .filter(CartLine::available)
                .mapToLong(CartLine::lineTotal)
                .sum();

        return new CartResponse(cart.getId(), cart.getBranchId(), lines, subtotal);
    }
}
