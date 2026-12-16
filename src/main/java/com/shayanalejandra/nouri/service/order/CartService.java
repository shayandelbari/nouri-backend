package com.shayanalejandra.nouri.service.order;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.google.cloud.Timestamp;
import com.shayanalejandra.nouri.dto.cart.CartItemRequest;
import com.shayanalejandra.nouri.dto.cart.CartResponse;
import com.shayanalejandra.nouri.entity.catalogue.Posting;
import com.shayanalejandra.nouri.entity.identity.User;
import com.shayanalejandra.nouri.entity.order.Cart;
import com.shayanalejandra.nouri.entity.order.CartItem;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.catalogue.PostingRepository;
import com.shayanalejandra.nouri.repository.order.CartRepository;
import com.shayanalejandra.nouri.service.identity.UserService;

import lombok.RequiredArgsConstructor;

/**
 * The client's cart (carts/{clientId}): one cart per client, holding items from ONE branch only,
 * because the whole order is picked up at that branch. The first item decides the branch;
 * when the last item is removed the cart is deleted, so the next item can be from any branch.
 * clientId is always the caller's uid from the verified token, so a client only reaches its own cart.
 * The cart stores no prices: they're read live from the postings (see CartResponse) and copied at checkout.
 * Nothing is reserved while it sits in the cart: stock only goes down at checkout (CheckoutService).
 */
@Service
@RequiredArgsConstructor
public class CartService {

    private final CartRepository cartRepository;
    private final PostingRepository postingRepository;
    private final UserService userService;

    /**
     * Adds a posting to the cart, creating the cart if needed.
     * If the posting is already in the cart, the quantities are added together.
     * Fails if the caller isn't a client (403), the posting doesn't exist (404), the cart has items
     * from another branch (409) or the posting can't be bought in that quantity (409, see requireAvailable)
     */
    public CartResponse addItem(String clientId, CartItemRequest request) {
        userService.requireProfile(clientId, User.UserRole.CLIENT);

        Posting posting = postingRepository.findById(request.postingId())
                .orElseThrow(() -> new NotFoundException("Posting not found"));

        //A missing or ABANDONED cart is replaced by a new, empty one for this posting's branch
        Cart cart = cartRepository.findById(clientId)
                .filter(existing -> existing.getStatus() == Cart.CartStatus.ACTIVE)
                .orElseGet(() -> newCart(clientId, posting.getBranchId()));

        //One branch per cart: the client has to empty the cart before ordering somewhere else
        //Like in real life food applications, prevents multiple carts withholding items
        if (!Objects.equals(cart.getBranchId(), posting.getBranchId())) {
            throw new ConflictException("Your cart has items from another branch. Empty it before adding this one");
        }

        //
        Optional<CartItem> existingItem = findItem(cart, posting.getId());
        int newQuantity = request.quantity() + existingItem.map(CartItem::getQuantity).orElse(0);

        requireAvailable(posting, newQuantity);

        //ifPresentOrElse: update the existing line, or add a new one (CartItem's @AllArgsConstructor: postingId, quantity)
        existingItem.ifPresentOrElse(
                item -> item.setQuantity(newQuantity),
                () -> cart.getItems().add(new CartItem(posting.getId(), newQuantity)));

        return toResponse(cartRepository.save(cart));
    }

    /**
     * Sets the quantity of a posting that's already in the cart.
     * Fails if there's no cart, the posting isn't in it (404) or that quantity can't be bought (409)
     */
    public CartResponse updateQuantity(String clientId, CartItemRequest request) {
        Cart cart = findCart(clientId);
        CartItem item = findItem(cart, request.postingId())
                .orElseThrow(() -> new NotFoundException("This posting isn't in your cart"));

        Posting posting = postingRepository.findById(request.postingId())
                .orElseThrow(() -> new NotFoundException("Posting not found"));

        requireAvailable(posting, request.quantity());

        item.setQuantity(request.quantity());
        return toResponse(cartRepository.save(cart));
    }

    /**
     * Removes a posting from the cart. Removing the last one deletes the cart (returns null -> 204 in the controller).
     * 404 if there's no cart or the posting isn't in it
     */
    public CartResponse removeItem(String clientId, String postingId) {
        Cart cart = findCart(clientId);

        //removeIf returns false when nothing matched
        if (!cart.getItems().removeIf(item -> Objects.equals(item.getPostingId(), postingId))) {
            throw new NotFoundException("This posting isn't in your cart");
        }

        if (cart.getItems().isEmpty()) {
            cartRepository.deleteById(clientId);
            return null;
        }
        return toResponse(cartRepository.save(cart));
    }

    /** Empties the cart by deleting its document: the next addItem creates it again. 404 if there's no cart. */
    public void clearCart(String clientId) {
        findCart(clientId);
        cartRepository.deleteById(clientId);
    }

    /** The caller's cart with live prices. 404 if it has none. */
    public CartResponse getCart(String clientId) {
        return toResponse(findCart(clientId));
    }

    /**
     * Checks that a quantity of a posting can be bought right now. Also used by CheckoutService.
     * 409 if the posting isn't ACTIVE, its expiry date passed, there isn't enough stock or it's over maxPerOrder
     */
    static void requireAvailable(Posting posting, int quantity) {
        //Timestamp.compareTo: negative/0 = expiryDate is now or earlier
        if (posting.getStatus() != Posting.PostingStatus.ACTIVE
                || posting.getExpiryDate().compareTo(Timestamp.now()) <= 0) {
            throw new ConflictException("This posting is no longer available");
        }
        if (quantity > posting.getInventory()) {
            throw new ConflictException("Only " + posting.getInventory() + " left for this posting");
        }
        //maxPerOrder null = no limit
        if (posting.getMaxPerOrder() != null && quantity > posting.getMaxPerOrder()) {
            throw new ConflictException("You can order at most " + posting.getMaxPerOrder() + " of this posting");
        }
    }


    /** Help function: the caller's ACTIVE cart or 404 */
    private Cart findCart(String clientId) {
        return cartRepository.findById(clientId)
                .filter(cart -> cart.getStatus() == Cart.CartStatus.ACTIVE)
                .orElseThrow(() -> new NotFoundException("Your cart is empty"));
    }

    /** Help function: the cart's line for this posting, if any */
    private static Optional<CartItem> findItem(Cart cart, String postingId) {
        return cart.getItems().stream()
                .filter(item -> Objects.equals(item.getPostingId(), postingId))
                .findFirst();
    }

    /** Help function: a new empty cart for one branch. Its id is the client's uid, so save() creates carts/{clientId} */
    private static Cart newCart(String clientId, String branchId) {
        Cart cart = new Cart();
        cart.setId(clientId);
        cart.setClientId(clientId);
        cart.setBranchId(branchId);
        return cart;
    }

    /** Help function: loads the cart's postings in one batch (findAllByIds) and builds the response with live prices */
    private CartResponse toResponse(Cart cart) {
        Map<String, Posting> postings = postingRepository.findAllByIds(
                cart.getItems().stream().map(CartItem::getPostingId).toList());
        return CartResponse.from(cart, postings);
    }
}
