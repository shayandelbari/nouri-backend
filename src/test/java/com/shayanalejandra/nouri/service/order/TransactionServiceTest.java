package com.shayanalejandra.nouri.service.order;

import static com.shayanalejandra.nouri.service.order.CartServiceTest.activePosting;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.shayanalejandra.nouri.dto.transaction.PickupRequest;
import com.shayanalejandra.nouri.dto.transaction.TransactionResponse;
import com.shayanalejandra.nouri.entity.catalogue.Posting;
import com.shayanalejandra.nouri.entity.order.Transaction;
import com.shayanalejandra.nouri.entity.order.TransactionItem;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.ForbiddenException;
import com.shayanalejandra.nouri.repository.catalogue.PostingRepository;
import com.shayanalejandra.nouri.repository.order.TransactionRepository;

/** Unit tests for orders after checkout: who can see them, pickup, and cancelling with stock given back. */
@ExtendWith(MockitoExtension.class)
class TransactionServiceTest {

    private static final String CLIENT = "client-1";
    private static final String RESTAURANT = "restaurant-1";

    @Mock
    private TransactionRepository transactionRepository;
    @Mock
    private PostingRepository postingRepository;

    @InjectMocks
    private TransactionService transactionService;

    private final com.google.cloud.firestore.Transaction tx = mock(com.google.cloud.firestore.Transaction.class);

    // -- getOrder --

    @Test
    void getOrder_client_seesPickupCode_restaurant_doesNot() {
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(order(Transaction.TransactionStatus.PAID)));

        assertThat(transactionService.getOrder("o1", CLIENT).pickupCode()).isEqualTo("123456");
        assertThat(transactionService.getOrder("o1", RESTAURANT).pickupCode()).isNull();
    }

    @Test
    void getOrder_someoneElse_isForbidden() {
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(order(Transaction.TransactionStatus.PAID)));

        assertThatThrownBy(() -> transactionService.getOrder("o1", "stranger")).isInstanceOf(ForbiddenException.class);
    }

    // -- confirmPickup --

    @Test
    void confirmPickup_wrongCode_isConflict() {
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(order(Transaction.TransactionStatus.PAID)));

        assertThatThrownBy(() -> transactionService.confirmPickup("o1", new PickupRequest("000000"), RESTAURANT))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Wrong pickup code");
    }

    @Test
    void confirmPickup_notPaid_isConflict() {
        when(transactionRepository.findById("o1"))
                .thenReturn(Optional.of(order(Transaction.TransactionStatus.PENDING_PAYMENT)));

        assertThatThrownBy(() -> transactionService.confirmPickup("o1", new PickupRequest("123456"), RESTAURANT))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void confirmPickup_anotherRestaurant_isForbidden() {
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(order(Transaction.TransactionStatus.PAID)));

        assertThatThrownBy(() -> transactionService.confirmPickup("o1", new PickupRequest("123456"), "other"))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void confirmPickup_rightCode_marksPickedUp() {
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(order(Transaction.TransactionStatus.PAID)));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TransactionResponse response = transactionService.confirmPickup("o1", new PickupRequest("123456"), RESTAURANT);

        assertThat(response.status()).isEqualTo(Transaction.TransactionStatus.PICKED_UP);
        assertThat(response.pickedUpAt()).isNotNull();
    }

    // -- cancelOrder --

    @Test
    void cancelOrder_givesStockBack_andReactivatesSoldOutPosting() {
        Transaction order = order(Transaction.TransactionStatus.PENDING_PAYMENT);
        Posting soldOut = activePosting("p1", "branch-1", 0, null);
        soldOut.setStatus(Posting.PostingStatus.SOLD_OUT);
        stubTransaction(order);
        when(postingRepository.findAllByIds(eq(tx), anyCollection())).thenReturn(Map.of("p1", soldOut));
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(order));

        TransactionResponse response = transactionService.cancelOrder("o1", CLIENT);

        assertThat(soldOut.getInventory()).isEqualTo(2);
        assertThat(soldOut.getStatus()).isEqualTo(Posting.PostingStatus.ACTIVE);
        assertThat(response.status()).isEqualTo(Transaction.TransactionStatus.CANCELLED);
        verify(postingRepository).save(tx, soldOut);
    }

    @Test
    void cancelOrder_alreadyPaid_isConflict_andWritesNothing() {
        stubTransaction(order(Transaction.TransactionStatus.PAID));

        assertThatThrownBy(() -> transactionService.cancelOrder("o1", CLIENT)).isInstanceOf(ConflictException.class);
        verify(transactionRepository, never()).save(eq(tx), any(Transaction.class));
    }

    @Test
    void cancelOrder_anotherClientsOrder_isForbidden() {
        stubTransaction(order(Transaction.TransactionStatus.PENDING_PAYMENT));

        assertThatThrownBy(() -> transactionService.cancelOrder("o1", "other-client"))
                .isInstanceOf(ForbiddenException.class);
    }


    /** Help function: runInTransaction runs the service's lambda with the mock transaction, which finds this order */
    private void stubTransaction(Transaction order) {
        when(transactionRepository.runInTransaction(any())).thenAnswer(invocation -> {
            com.google.cloud.firestore.Transaction.Function<?> work = invocation.getArgument(0);
            return work.updateCallback(tx);
        });
        when(transactionRepository.findById(tx, "o1")).thenReturn(Optional.of(order));
    }

    /** Help function: order o1 of CLIENT at RESTAURANT, 2 units of posting p1, pickup code 123456 */
    private static Transaction order(Transaction.TransactionStatus status) {
        Transaction order = new Transaction();
        order.setId("o1");
        order.setClientId(CLIENT);
        order.setRestaurantId(RESTAURANT);
        order.setStatus(status);
        order.setPickupCode("123456");
        //@AllArgsConstructor order: (postingId, foodItemId, itemName, unitPrice, originalPrice, quantity)
        order.setItems(new ArrayList<>(List.of(new TransactionItem("p1", "food-p1", "Food", 500, 1000, 2))));
        return order;
    }
}
