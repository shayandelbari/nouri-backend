package com.shayanalejandra.nouri.service.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.google.cloud.Timestamp;
import com.shayanalejandra.nouri.dto.cart.CartItemRequest;
import com.shayanalejandra.nouri.dto.cart.CartResponse;
import com.shayanalejandra.nouri.entity.catalogue.Posting;
import com.shayanalejandra.nouri.entity.identity.User;
import com.shayanalejandra.nouri.entity.order.Cart;
import com.shayanalejandra.nouri.entity.order.CartItem;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.ForbiddenException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.catalogue.PostingRepository;
import com.shayanalejandra.nouri.repository.order.CartRepository;
import com.shayanalejandra.nouri.service.identity.UserService;

/**
 * Unit tests for the cart rules: one branch per cart, stock/maxPerOrder/expiry checks (requireAvailable),
 * and the client profile check. Repositories and UserService are mocks, so nothing touches Firestore.
 */
@ExtendWith(MockitoExtension.class)
class CartServiceTest {

    private static final String CLIENT = "client-1";
    private static final String BRANCH = "branch-1";

    @Mock
    private CartRepository cartRepository;
    @Mock
    private PostingRepository postingRepository;
    @Mock
    private UserService userService;

    @InjectMocks
    private CartService cartService;

    // -- addItem --

    @Test
    void addItem_noProfile_isForbidden_andTouchesNothing() {
        when(userService.requireProfile(CLIENT, User.UserRole.CLIENT))
                .thenThrow(new ForbiddenException("Create your client profile first"));

        assertThatThrownBy(() -> cartService.addItem(CLIENT, new CartItemRequest("p1", 1)))
                .isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(cartRepository, postingRepository);
    }

    @Test
    void addItem_noCartYet_createsCartForThePostingsBranch() {
        Posting posting = activePosting("p1", BRANCH, 5, null);
        when(postingRepository.findById("p1")).thenReturn(Optional.of(posting));
        when(cartRepository.findById(CLIENT)).thenReturn(Optional.empty());
        stubSaveAndResponse(posting);

        CartResponse response = cartService.addItem(CLIENT, new CartItemRequest("p1", 2));

        assertThat(response.id()).isEqualTo(CLIENT); //carts/{clientId}
        assertThat(response.branchId()).isEqualTo(BRANCH);
        assertThat(response.items()).singleElement()
                .satisfies(line -> assertThat(line.quantity()).isEqualTo(2));
    }

    @Test
    void addItem_postingAlreadyInCart_addsQuantitiesTogether() {
        Posting posting = activePosting("p1", BRANCH, 5, null);
        when(postingRepository.findById("p1")).thenReturn(Optional.of(posting));
        when(cartRepository.findById(CLIENT)).thenReturn(Optional.of(cart(BRANCH, new CartItem("p1", 2))));
        stubSaveAndResponse(posting);

        CartResponse response = cartService.addItem(CLIENT, new CartItemRequest("p1", 3));

        assertThat(response.items()).singleElement()
                .satisfies(line -> assertThat(line.quantity()).isEqualTo(5));
    }

    @Test
    void addItem_fromAnotherBranch_isConflict() {
        when(postingRepository.findById("p2")).thenReturn(Optional.of(activePosting("p2", "branch-2", 5, null)));
        when(cartRepository.findById(CLIENT)).thenReturn(Optional.of(cart(BRANCH, new CartItem("p1", 1))));

        assertThatThrownBy(() -> cartService.addItem(CLIENT, new CartItemRequest("p2", 1)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("another branch");
        verify(cartRepository, never()).save(any(Cart.class));
    }

    @Test
    void addItem_moreThanInventory_isConflict() {
        when(postingRepository.findById("p1")).thenReturn(Optional.of(activePosting("p1", BRANCH, 2, null)));
        when(cartRepository.findById(CLIENT)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> cartService.addItem(CLIENT, new CartItemRequest("p1", 3)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Only 2 left");
    }

    @Test
    void addItem_existingQuantityPushesOverInventory_isConflict() {
        when(postingRepository.findById("p1")).thenReturn(Optional.of(activePosting("p1", BRANCH, 4, null)));
        when(cartRepository.findById(CLIENT)).thenReturn(Optional.of(cart(BRANCH, new CartItem("p1", 3))));

        //3 already in the cart + 2 more = 5 > 4 in stock
        assertThatThrownBy(() -> cartService.addItem(CLIENT, new CartItemRequest("p1", 2)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void addItem_overMaxPerOrder_isConflict() {
        when(postingRepository.findById("p1")).thenReturn(Optional.of(activePosting("p1", BRANCH, 10, 2)));
        when(cartRepository.findById(CLIENT)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> cartService.addItem(CLIENT, new CartItemRequest("p1", 3)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("at most 2");
    }

    @Test
    void addItem_postingNotFound_isNotFound() {
        when(postingRepository.findById("p1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> cartService.addItem(CLIENT, new CartItemRequest("p1", 1)))
                .isInstanceOf(NotFoundException.class);
    }

    // -- requireAvailable (shared with CheckoutService) --

    @Test
    void requireAvailable_postingNotActive_isConflict() {
        Posting posting = activePosting("p1", BRANCH, 5, null);
        posting.setStatus(Posting.PostingStatus.SOLD_OUT);

        assertThatThrownBy(() -> CartService.requireAvailable(posting, 1))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("no longer available");
    }

    @Test
    void requireAvailable_expired_isConflict() {
        Posting posting = activePosting("p1", BRANCH, 5, null);
        posting.setExpiryDate(timestampIn(-60)); //a minute ago

        assertThatThrownBy(() -> CartService.requireAvailable(posting, 1))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void requireAvailable_exactlyInventoryAndMax_isAllowed() {
        CartService.requireAvailable(activePosting("p1", BRANCH, 3, 3), 3);
    }

    // -- removeItem / clearCart --

    @Test
    void removeItem_lastItem_deletesCart_andReturnsNull() {
        when(cartRepository.findById(CLIENT)).thenReturn(Optional.of(cart(BRANCH, new CartItem("p1", 1))));

        assertThat(cartService.removeItem(CLIENT, "p1")).isNull();
        verify(cartRepository).deleteById(CLIENT);
    }

    @Test
    void removeItem_notInCart_isNotFound() {
        when(cartRepository.findById(CLIENT)).thenReturn(Optional.of(cart(BRANCH, new CartItem("p1", 1))));

        assertThatThrownBy(() -> cartService.removeItem(CLIENT, "p2")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void getCart_abandonedCart_isNotFound() {
        Cart abandoned = cart(BRANCH, new CartItem("p1", 1));
        abandoned.setStatus(Cart.CartStatus.ABANDONED);
        when(cartRepository.findById(CLIENT)).thenReturn(Optional.of(abandoned));

        assertThatThrownBy(() -> cartService.getCart(CLIENT)).isInstanceOf(NotFoundException.class);
    }


    /** Help function: save() returns what it was given, and the response looks the posting up */
    private void stubSaveAndResponse(Posting posting) {
        //thenAnswer: return the argument itself, like Firestore returning the saved document
        when(cartRepository.save(any(Cart.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(postingRepository.findAllByIds(anyCollection())).thenReturn(Map.of(posting.getId(), posting));
    }

    /** Help function: an ACTIVE posting that expires in an hour */
    static Posting activePosting(String id, String branchId, int inventory, Integer maxPerOrder) {
        Posting posting = new Posting();
        posting.setId(id);
        posting.setBranchId(branchId);
        posting.setRestaurantId("restaurant-1");
        posting.setFoodItemId("food-" + id);
        posting.setFoodName("Food " + id);
        posting.setPrice(500);
        posting.setOriginalPrice(1000);
        posting.setInventory(inventory);
        posting.setMaxPerOrder(maxPerOrder);
        posting.setStatus(Posting.PostingStatus.ACTIVE);
        posting.setExpiryDate(timestampIn(3600));
        return posting;
    }

    /** Help function: an ACTIVE cart of this client at one branch */
    static Cart cart(String branchId, CartItem... items) {
        Cart cart = new Cart();
        cart.setId(CLIENT);
        cart.setClientId(CLIENT);
        cart.setBranchId(branchId);
        cart.setItems(new ArrayList<>(List.of(items))); //mutable: the service adds and removes lines
        return cart;
    }

    /** Help function: now + seconds (negative = in the past), as a Firestore Timestamp */
    static Timestamp timestampIn(long seconds) {
        Instant instant = Instant.now().plusSeconds(seconds);
        return Timestamp.ofTimeSecondsAndNanos(instant.getEpochSecond(), instant.getNano());
    }
}
