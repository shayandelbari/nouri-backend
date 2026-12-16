package com.shayanalejandra.nouri.controller.order;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.shayanalejandra.nouri.dto.transaction.CancelRequest;
import com.shayanalejandra.nouri.dto.transaction.PaymentResponse;
import com.shayanalejandra.nouri.dto.transaction.PickupRequest;
import com.shayanalejandra.nouri.dto.transaction.TransactionResponse;
import com.shayanalejandra.nouri.security.ClientOnly;
import com.shayanalejandra.nouri.security.CurrentUid;
import com.shayanalejandra.nouri.security.RestaurantOnly;
import com.shayanalejandra.nouri.service.order.TransactionService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Orders. Clients see, pay and cancel (unpaid) their own; restaurants see theirs, confirm pickups and cancel
 * (until pickup). PAID only comes from Stripe (StripeWebhookController), and timeouts/no-shows
 * from OrderScheduler: see TransactionService for the full table of who changes which status.
 * Orders are created by checkout (POST /api/carts/me/checkout). The caller's id is their uid from the verified token.
 * See FoodItemController for what each Spring annotation does.
 */
@RestController
@RequestMapping("/api/transactions")
@RequiredArgsConstructor
public class TransactionController {

    private final TransactionService transactionService;

    /** Client: its order history. */
    @ClientOnly
    @GetMapping("/me")
    public List<TransactionResponse> getMyOrders(@CurrentUid String uid) {
        return transactionService.getMyOrders(uid);
    }

    /** Restaurant: orders from all of its branches. */
    @RestaurantOnly
    @GetMapping("/restaurant")
    public List<TransactionResponse> getRestaurantOrders(@CurrentUid String uid) {
        return transactionService.getRestaurantOrders(uid);
    }

    /** The client or the restaurant of the order. 403 for anyone else. */
    @GetMapping("/{id}")
    public TransactionResponse getOrder(@CurrentUid String uid, @PathVariable String id) {
        return transactionService.getOrder(id, uid);
    }

    /**
     * Client: the clientSecret for Stripe's payment sheet. Call it right after checkout, and again to retry.
     * 409 if the order isn't PENDING_PAYMENT anymore, 502 if Stripe doesn't answer.
     */
    @ClientOnly
    @PostMapping("/{id}/payment")
    public PaymentResponse startPayment(@CurrentUid String uid, @PathVariable String id) {
        return transactionService.startPayment(id, uid);
    }

    /** Restaurant: PAID -> PICKED_UP with the client's code. 409 if not paid or the code is wrong. */
    @RestaurantOnly
    @PatchMapping("/{id}/pickup")
    public TransactionResponse confirmPickup(@CurrentUid String uid, @PathVariable String id,
                                             @Valid @RequestBody PickupRequest request) {
        return transactionService.confirmPickup(id, request, uid);
    }

    /** Client: PENDING_PAYMENT -> CANCELLED, stock given back. 409 from any other status (a paid order can't be). */
    @ClientOnly
    @PatchMapping("/{id}/cancel")
    public TransactionResponse cancelOrder(@CurrentUid String uid, @PathVariable String id) {
        return transactionService.cancelOrder(id, uid);
    }

    /** Restaurant: PENDING_PAYMENT/PAID -> CANCELLED with a reason; stock back, full refund if paid. 409 once picked up or closed. */
    @RestaurantOnly
    @PatchMapping("/{id}/restaurant-cancel")
    public TransactionResponse cancelByRestaurant(@CurrentUid String uid, @PathVariable String id,
                                                  @Valid @RequestBody CancelRequest request) {
        return transactionService.cancelByRestaurant(id, request, uid);
    }
}
