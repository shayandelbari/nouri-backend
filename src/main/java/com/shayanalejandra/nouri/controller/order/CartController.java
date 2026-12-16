package com.shayanalejandra.nouri.controller.order;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.shayanalejandra.nouri.dto.cart.CartItemRequest;
import com.shayanalejandra.nouri.dto.cart.CartResponse;
import com.shayanalejandra.nouri.dto.transaction.TransactionResponse;
import com.shayanalejandra.nouri.service.order.CartService;
import com.shayanalejandra.nouri.service.order.CheckoutService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * The signed-in client's cart (only one, items from one branch) and checkout.
 * "me" = the caller's uid from the verified token (same as /api/clients/me).
 * See FoodItemController for what each Spring annotation does.
 */
@RestController
@RequestMapping("/api/carts/me")
@RequiredArgsConstructor
public class CartController {

    private final CartService cartService;
    private final CheckoutService checkoutService;

    /** The cart with live prices. 404 if it's empty. */
    @GetMapping
    public CartResponse getCart(@AuthenticationPrincipal Jwt token) {
        return cartService.getCart(token.getSubject());
    }

    /** Adds a posting. 409 if the cart has items from another branch or it can't be bought in that quantity. */
    @PostMapping("/items")
    public CartResponse addItem(@AuthenticationPrincipal Jwt token, @Valid @RequestBody CartItemRequest request) {
        return cartService.addItem(token.getSubject(), request);
    }

    /** Sets the quantity of a posting already in the cart. 404 if it isn't there. */
    @PutMapping("/items")
    public CartResponse updateQuantity(@AuthenticationPrincipal Jwt token,
                                       @Valid @RequestBody CartItemRequest request) {
        return cartService.updateQuantity(token.getSubject(), request);
    }

    /** 200 with the updated cart, or 204 No Content if that was the last item (the cart is deleted). */
    @DeleteMapping("/items/{postingId}")
    public ResponseEntity<CartResponse> removeItem(@AuthenticationPrincipal Jwt token,
                                                   @PathVariable String postingId) {
        CartResponse cart = cartService.removeItem(token.getSubject(), postingId);
        return cart == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(cart);
    }

    /** 204 No Content. Empties the whole cart. */
    @DeleteMapping
    public ResponseEntity<Void> clearCart(@AuthenticationPrincipal Jwt token) {
        cartService.clearCart(token.getSubject());
        return ResponseEntity.noContent().build();
    }

    /**
     * 201 Created: the new order (PENDING_PAYMENT). The cart is deleted.
     * 409 if another order is still in progress or any item can't be bought anymore.
     */
    @PostMapping("/checkout")
    public ResponseEntity<TransactionResponse> checkout(@AuthenticationPrincipal Jwt token) {
        TransactionResponse created = checkoutService.checkout(token.getSubject());
        return ResponseEntity.created(URI.create("/api/transactions/" + created.id())).body(created);
    }
}
