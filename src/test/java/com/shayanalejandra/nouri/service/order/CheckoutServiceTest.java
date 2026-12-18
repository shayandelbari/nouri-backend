package com.shayanalejandra.nouri.service.order;

import static com.shayanalejandra.nouri.service.order.CartServiceTest.activePosting;
import static com.shayanalejandra.nouri.service.order.CartServiceTest.cart;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.shayanalejandra.nouri.config.OrderProperties;
import com.shayanalejandra.nouri.dto.transaction.TransactionResponse;
import com.shayanalejandra.nouri.entity.catalogue.Posting;
import com.shayanalejandra.nouri.entity.order.Cart;
import com.shayanalejandra.nouri.entity.order.CartItem;
import com.shayanalejandra.nouri.entity.order.Transaction;
import com.shayanalejandra.nouri.entity.restaurant.Branch;
import com.shayanalejandra.nouri.entity.restaurant.SpecialHours;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.repository.catalogue.PostingRepository;
import com.shayanalejandra.nouri.repository.order.CartRepository;
import com.shayanalejandra.nouri.repository.order.TransactionRepository;
import com.shayanalejandra.nouri.repository.restaurant.BranchRepository;
import com.shayanalejandra.nouri.service.identity.UserService;

/**
 * Unit tests for checkout: one order at a time, stock re-checked and reserved, totals and taxes.
 * runInTransaction is stubbed to run the service's lambda right away with a mock Firestore transaction,
 * so the code inside the lambda really runs, but every read/write goes to the mocked repositories.
 */
@ExtendWith(MockitoExtension.class)
class CheckoutServiceTest {

    private static final String CLIENT = "client-1";
    private static final String BRANCH = "branch-1";

    @Mock
    private CartRepository cartRepository;
    @Mock
    private PostingRepository postingRepository;
    @Mock
    private TransactionRepository transactionRepository;
    @Mock
    private BranchRepository branchRepository;
    @Mock
    private UserService userService;

    private CheckoutService checkoutService;

    //Firestore's Transaction (not the order entity, which has the same simple name)
    private final com.google.cloud.firestore.Transaction tx = mock(com.google.cloud.firestore.Transaction.class);

    private Branch branch;

    //Built by hand (not @InjectMocks): OrderProperties is a real value, not a mock
    @BeforeEach
    void setUp() {
        //payment timeout 15m, pickup window 30m (at least 15m), pickup reminder 15m
        checkoutService = new CheckoutService(cartRepository, postingRepository, transactionRepository,
                branchRepository, new OrderProperties(Duration.ofMinutes(15), Duration.ofMinutes(30),
                Duration.ofMinutes(15), Duration.ofMinutes(15)));
        branch = new Branch();
        branch.setId(BRANCH);
        branch.setRestaurantId("restaurant-1");
        branch.setRestaurantName("Resto");
        branch.setName("Downtown");
    }

    @Test
    void checkout_orderAlreadyInProgress_isConflict() {
        when(transactionRepository.existsOpenByClientId(CLIENT)).thenReturn(true);

        assertThatThrownBy(() -> checkoutService.checkout(CLIENT))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already have an order");
        verify(transactionRepository, never()).runInTransaction(any());
    }

    @Test
    void checkout_reservesStock_snapshotsPrices_andDeletesCart() {
        Posting lastUnits = activePosting("p1", BRANCH, 2, null); //all 2 bought -> SOLD_OUT
        Posting plenty = activePosting("p2", BRANCH, 10, null);
        Cart cart = cart(BRANCH, new CartItem("p1", 2), new CartItem("p2", 1));
        stubCheckout(cart, lastUnits, plenty);

        //Capture the order the service builds, then hand it back when it's read after the commit
        ArgumentCaptor<Transaction> order = ArgumentCaptor.forClass(Transaction.class);
        when(transactionRepository.save(eq(tx), order.capture())).thenReturn("order-1");
        when(transactionRepository.findById("order-1")).thenAnswer(invocation -> Optional.of(order.getValue()));

        TransactionResponse response = checkoutService.checkout(CLIENT);

        assertThat(lastUnits.getInventory()).isZero();
        assertThat(lastUnits.getStatus()).isEqualTo(Posting.PostingStatus.SOLD_OUT);
        assertThat(plenty.getInventory()).isEqualTo(9);
        assertThat(plenty.getStatus()).isEqualTo(Posting.PostingStatus.ACTIVE);
        verify(postingRepository).save(tx, lastUnits);
        verify(postingRepository).save(tx, plenty);
        verify(cartRepository).deleteById(tx, CLIENT);

        //3 units at 500 cents; GST 5% = 75, QST 9.975% = 149.625 -> 150
        assertThat(response.subtotal()).isEqualTo(1500);
        assertThat(response.gst()).isEqualTo(75);
        assertThat(response.qst()).isEqualTo(150);
        assertThat(response.total()).isEqualTo(1725);
        assertThat(response.status()).isEqualTo(Transaction.TransactionStatus.PENDING_PAYMENT);
        assertThat(response.pickupCode()).matches("\\d{6}");
        assertThat(response.restaurantId()).isEqualTo("restaurant-1");
    }

    @Test
    void checkout_stockRanOutSinceAddedToCart_isConflict_andWritesNothing() {
        Posting posting = activePosting("p1", BRANCH, 1, null); //someone else bought the rest
        stubCheckout(cart(BRANCH, new CartItem("p1", 3)), posting);

        assertThatThrownBy(() -> checkoutService.checkout(CLIENT)).isInstanceOf(ConflictException.class);
        verify(postingRepository, never()).save(eq(tx), any(Posting.class));
        verify(cartRepository, never()).deleteById(eq(tx), any());
        verify(transactionRepository, never()).save(eq(tx), any(Transaction.class));
    }

    @Test
    void checkout_keepsTheLatestPickup_untilPaid() {
        Posting posting = activePosting("p1", BRANCH, 5, null); //expires in 1 hour, no hours on the branch
        stubCheckout(cart(BRANCH, new CartItem("p1", 1)), posting);
        ArgumentCaptor<Transaction> order = ArgumentCaptor.forClass(Transaction.class);
        when(transactionRepository.save(eq(tx), order.capture())).thenReturn("order-1");
        when(transactionRepository.findById("order-1")).thenAnswer(invocation -> Optional.of(order.getValue()));

        checkoutService.checkout(CLIENT);

        assertThat(order.getValue().getPickupEnd()).isEqualTo(posting.getExpiryDate());
        assertThat(order.getValue().getPickupLimit()).isEqualTo(Transaction.PickupLimit.POSTING_EXPIRY);
    }

    @Test
    void checkout_postingExpiresIn20Minutes_isStillAllowed() {
        Posting posting = activePosting("p1", BRANCH, 5, null);
        posting.setExpiryDate(CartServiceTest.timestampIn(20 * 60)); //less than 30m, more than the 15m minimum
        stubCheckout(cart(BRANCH, new CartItem("p1", 1)), posting);
        ArgumentCaptor<Transaction> order = ArgumentCaptor.forClass(Transaction.class);
        when(transactionRepository.save(eq(tx), order.capture())).thenReturn("order-1");
        when(transactionRepository.findById("order-1")).thenAnswer(invocation -> Optional.of(order.getValue()));

        TransactionResponse response = checkoutService.checkout(CLIENT);

        assertThat(response.pickupLimit()).isEqualTo(Transaction.PickupLimit.POSTING_EXPIRY);
    }

    @Test
    void checkout_postingExpiresWithinTheMinimumPickupWindow_isConflict_andWritesNothing() {
        Posting posting = activePosting("p1", BRANCH, 5, null);
        posting.setExpiryDate(CartServiceTest.timestampIn(10 * 60)); //10 minutes left: less than the 15m minimum
        stubCheckout(cart(BRANCH, new CartItem("p1", 1)), posting);

        assertThatThrownBy(() -> checkoutService.checkout(CLIENT))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Too late");
        verify(transactionRepository, never()).save(eq(tx), any(Transaction.class));
    }

    @Test
    void checkout_branchClosedToday_isConflict() {
        //A closed special day today (Montreal), even though the posting has an hour left
        String today = LocalDate.now(ZoneId.of("America/Montreal")).toString();
        branch.setSpecialHours(List.of(new SpecialHours(today, true, null, null, "Holiday")));
        stubCheckout(cart(BRANCH, new CartItem("p1", 1)), activePosting("p1", BRANCH, 5, null));

        assertThatThrownBy(() -> checkoutService.checkout(CLIENT))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Too late");
    }

    @Test
    void checkout_postingDeleted_isConflict() {
        stubCheckout(cart(BRANCH, new CartItem("gone", 1)));

        assertThatThrownBy(() -> checkoutService.checkout(CLIENT))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("no longer exists");
    }


    /**
     * Help function: a client with no open order, this cart, its branch, and these postings.
     * runInTransaction runs the service's lambda (work.updateCallback) with the mock transaction
     */
    private void stubCheckout(Cart cart, Posting... postings) {
        when(transactionRepository.existsOpenByClientId(CLIENT)).thenReturn(false);
        when(cartRepository.findById(CLIENT)).thenReturn(Optional.of(cart));
        when(branchRepository.findById(BRANCH)).thenReturn(Optional.of(branch));
        when(transactionRepository.runInTransaction(any())).thenAnswer(invocation -> {
            com.google.cloud.firestore.Transaction.Function<?> work = invocation.getArgument(0);
            return work.updateCallback(tx);
        });
        when(cartRepository.findById(tx, CLIENT)).thenReturn(Optional.of(cart));

        Map<String, Posting> byId = new HashMap<>();
        for (Posting posting : postings) {
            byId.put(posting.getId(), posting);
        }
        when(postingRepository.findAllByIds(eq(tx), anyCollection())).thenReturn(byId);
    }
}
