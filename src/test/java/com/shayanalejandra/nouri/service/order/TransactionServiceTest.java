package com.shayanalejandra.nouri.service.order;

import static com.shayanalejandra.nouri.service.order.CartServiceTest.activePosting;
import static com.shayanalejandra.nouri.service.order.CartServiceTest.timestampIn;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.shayanalejandra.nouri.config.OrderProperties;
import com.shayanalejandra.nouri.config.StripeProperties;
import com.shayanalejandra.nouri.dto.transaction.CancelRequest;
import com.shayanalejandra.nouri.dto.transaction.PaymentResponse;
import com.shayanalejandra.nouri.dto.transaction.PickupRequest;
import com.shayanalejandra.nouri.dto.transaction.TransactionResponse;
import com.shayanalejandra.nouri.entity.catalogue.Posting;
import com.shayanalejandra.nouri.entity.notification.Notification;
import com.shayanalejandra.nouri.entity.order.Transaction;
import com.shayanalejandra.nouri.entity.order.Transaction.TransactionStatus;
import com.shayanalejandra.nouri.entity.order.TransactionItem;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.ForbiddenException;
import com.shayanalejandra.nouri.exception.PaymentProviderException;
import com.shayanalejandra.nouri.repository.catalogue.PostingRepository;
import com.shayanalejandra.nouri.repository.order.TransactionRepository;
import com.stripe.model.PaymentIntent;

/**
 * Unit tests for orders after checkout: who can see them, payment, pickup, cancelling (client / restaurant),
 * the Stripe webhook's markPaid and the scheduled jobs.
 * PaymentService (Stripe) is a mock, so no test talks to Stripe.
 * runInTransaction is stubbed to run the service's lambda right away (same pattern as CheckoutServiceTest).
 */
@ExtendWith(MockitoExtension.class)
class TransactionServiceTest {

    private static final String CLIENT = "client-1";
    private static final String RESTAURANT = "restaurant-1";
    private static final String PAYMENT = "pi_123";
    private static final long TOTAL = 1150;

    @Mock
    private TransactionRepository transactionRepository;
    @Mock
    private PostingRepository postingRepository;
    @Mock
    private PaymentService paymentService;
    @Mock
    private OrderNotifications orderNotifications;

    private TransactionService transactionService;

    private final com.google.cloud.firestore.Transaction tx = mock(com.google.cloud.firestore.Transaction.class);

    //Built by hand (not @InjectMocks): the two properties records are real values, not mocks
    @BeforeEach
    void setUp() {
        transactionService = new TransactionService(transactionRepository, postingRepository, paymentService,
                //payment timeout 15m, pickup window 30m (at least 15m), pickup reminder 30m
                new OrderProperties(Duration.ofMinutes(15), Duration.ofMinutes(30), Duration.ofMinutes(15),
                        Duration.ofMinutes(30)),
                new StripeProperties("sk_test_x", "whsec_x", "cad"),
                orderNotifications);
    }

    // -- getOrder --

    @Test
    void getOrder_client_seesPickupCode_restaurant_doesNot() {
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(order(TransactionStatus.PAID)));

        assertThat(transactionService.getOrder("o1", CLIENT).pickupCode()).isEqualTo("123456");
        assertThat(transactionService.getOrder("o1", RESTAURANT).pickupCode()).isNull();
    }

    @Test
    void getOrder_someoneElse_isForbidden() {
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(order(TransactionStatus.PAID)));

        assertThatThrownBy(() -> transactionService.getOrder("o1", "stranger")).isInstanceOf(ForbiddenException.class);
    }

    // -- startPayment --

    @Test
    void startPayment_firstCall_createsPaymentIntent_andStoresItsId() {
        Transaction order = order(TransactionStatus.PENDING_PAYMENT);
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(order));
        when(paymentService.createPaymentIntent(order)).thenReturn(paymentIntent("requires_payment_method"));
        stubTransaction(order);

        PaymentResponse response = transactionService.startPayment("o1", CLIENT);

        assertThat(response.clientSecret()).isEqualTo("secret_123");
        assertThat(response.amount()).isEqualTo(TOTAL);
        assertThat(response.currency()).isEqualTo("cad");
        assertThat(order.getStripePaymentIntentId()).isEqualTo(PAYMENT);
        verify(transactionRepository).save(tx, order);
    }

    @Test
    void startPayment_retry_reusesTheSamePaymentIntent() {
        Transaction order = order(TransactionStatus.PENDING_PAYMENT);
        order.setStripePaymentIntentId(PAYMENT);
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(order));
        when(paymentService.retrievePaymentIntent(PAYMENT)).thenReturn(paymentIntent("requires_payment_method"));

        assertThat(transactionService.startPayment("o1", CLIENT).clientSecret()).isEqualTo("secret_123");
        verify(paymentService, never()).createPaymentIntent(any());
    }

    @Test
    void startPayment_alreadyPaid_isConflict() {
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(order(TransactionStatus.PAID)));

        assertThatThrownBy(() -> transactionService.startPayment("o1", CLIENT)).isInstanceOf(ConflictException.class);
        verifyNoInteractions(paymentService);
    }

    @Test
    void startPayment_lessThanTheMinimumPickupWindowLeft_isConflict() {
        Transaction order = order(TransactionStatus.PENDING_PAYMENT);
        order.setPickupEnd(timestampIn(10 * 60)); //latest pickup in 10 minutes: less than the 15m minimum
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> transactionService.startPayment("o1", CLIENT))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Too late to pay");
        verifyNoInteractions(paymentService);
    }

    @Test
    void startPayment_anotherClientsOrder_isForbidden() {
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(order(TransactionStatus.PENDING_PAYMENT)));

        assertThatThrownBy(() -> transactionService.startPayment("o1", "other-client"))
                .isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(paymentService);
    }

    // -- confirmPickup --

    @Test
    void confirmPickup_wrongCode_isConflict() {
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(order(TransactionStatus.PAID)));

        assertThatThrownBy(() -> transactionService.confirmPickup("o1", new PickupRequest("000000"), RESTAURANT))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Wrong pickup code");
    }

    @Test
    void confirmPickup_notPaid_isConflict() {
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(order(TransactionStatus.PENDING_PAYMENT)));

        assertThatThrownBy(() -> transactionService.confirmPickup("o1", new PickupRequest("123456"), RESTAURANT))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void confirmPickup_anotherRestaurant_isForbidden() {
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(order(TransactionStatus.PAID)));

        assertThatThrownBy(() -> transactionService.confirmPickup("o1", new PickupRequest("123456"), "other"))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void confirmPickup_rightCode_marksPickedUp_andTellsTheClient() {
        Transaction order = order(TransactionStatus.PAID);
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(order));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TransactionResponse response = transactionService.confirmPickup("o1", new PickupRequest("123456"), RESTAURANT);

        assertThat(response.status()).isEqualTo(TransactionStatus.PICKED_UP);
        assertThat(response.pickedUpAt()).isNotNull();
        verify(orderNotifications).pickedUp(order);
        verify(orderNotifications).refreshRestaurant(order);
    }

    // -- cancelOrder (client) --

    @Test
    void cancelOrder_givesStockBack_andReactivatesSoldOutPosting() {
        Transaction order = order(TransactionStatus.PENDING_PAYMENT);
        Posting soldOut = soldOutPosting();
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(order));
        stubTransaction(order);
        when(postingRepository.findAllByIds(eq(tx), anyCollection())).thenReturn(Map.of("p1", soldOut));

        TransactionResponse response = transactionService.cancelOrder("o1", CLIENT);

        assertThat(soldOut.getInventory()).isEqualTo(2);
        assertThat(soldOut.getStatus()).isEqualTo(Posting.PostingStatus.ACTIVE);
        assertThat(response.status()).isEqualTo(TransactionStatus.CANCELLED);
        verify(postingRepository).save(tx, soldOut);
    }

    @Test
    void cancelOrder_withPaymentStarted_cancelsTheStripePaymentFirst() {
        Transaction order = order(TransactionStatus.PENDING_PAYMENT);
        order.setStripePaymentIntentId(PAYMENT);
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(order));
        when(paymentService.cancelPaymentIntent(PAYMENT)).thenReturn(true);
        stubTransaction(order);

        assertThat(transactionService.cancelOrder("o1", CLIENT).status()).isEqualTo(TransactionStatus.CANCELLED);
    }

    @Test
    void cancelOrder_paymentAlreadyProcessing_isConflict_andWritesNothing() {
        Transaction order = order(TransactionStatus.PENDING_PAYMENT);
        order.setStripePaymentIntentId(PAYMENT);
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(order));
        when(paymentService.cancelPaymentIntent(PAYMENT)).thenReturn(false);

        assertThatThrownBy(() -> transactionService.cancelOrder("o1", CLIENT))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already being processed");
        verify(transactionRepository, never()).runInTransaction(any());
    }

    @Test
    void cancelOrder_paidOrder_isConflict_clientsCanNeverCancelAfterPaying() {
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(order(TransactionStatus.PAID)));

        assertThatThrownBy(() -> transactionService.cancelOrder("o1", CLIENT)).isInstanceOf(ConflictException.class);
        verify(transactionRepository, never()).runInTransaction(any());
        verifyNoInteractions(paymentService);
    }

    @Test
    void cancelOrder_anotherClientsOrder_isForbidden() {
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(order(TransactionStatus.PENDING_PAYMENT)));

        assertThatThrownBy(() -> transactionService.cancelOrder("o1", "other-client"))
                .isInstanceOf(ForbiddenException.class);
    }

    // -- cancelByRestaurant --

    @Test
    void cancelByRestaurant_paidOrder_givesStockBack_andRefundsInFull() {
        Transaction order = paidOrder();
        Posting soldOut = soldOutPosting();
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(order));
        stubTransaction(order);
        when(postingRepository.findAllByIds(eq(tx), anyCollection())).thenReturn(Map.of("p1", soldOut));
        //lenient: save(tx, order) inside the Firestore transaction is a different call than this one
        lenient().when(transactionRepository.save(any(Transaction.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TransactionResponse response = transactionService.cancelByRestaurant("o1", new CancelRequest("Out of bread"), RESTAURANT);

        verify(paymentService).refund(PAYMENT, TOTAL, "cancel-o1");
        assertThat(response.status()).isEqualTo(TransactionStatus.CANCELLED);
        assertThat(response.refundedAmount()).isEqualTo(TOTAL);
        assertThat(response.cancellationReason()).contains("Out of bread");
        verify(orderNotifications).cancelledByRestaurant(order, "Out of bread");
        assertThat(soldOut.getInventory()).isEqualTo(2);
    }

    @Test
    void cancelByRestaurant_refundFails_orderStaysCancelled_forTheRetryJob() {
        Transaction order = paidOrder();
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(order));
        stubTransaction(order);
        when(paymentService.refund(anyString(), anyLong(), anyString()))
                .thenThrow(new PaymentProviderException("Stripe down", null));

        TransactionResponse response = transactionService.cancelByRestaurant("o1", new CancelRequest("Closed"), RESTAURANT);

        assertThat(response.status()).isEqualTo(TransactionStatus.CANCELLED);
        assertThat(response.refundedAmount()).isZero(); //retryMissingRefunds picks it up
    }

    @Test
    void cancelByRestaurant_unpaidOrder_cancelsPayment_noRefund() {
        Transaction order = order(TransactionStatus.PENDING_PAYMENT);
        order.setStripePaymentIntentId(PAYMENT);
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(order));
        stubTransaction(order);

        transactionService.cancelByRestaurant("o1", new CancelRequest("Closed"), RESTAURANT);

        verify(paymentService).cancelPaymentIntent(PAYMENT);
        verify(paymentService, never()).refund(anyString(), anyLong(), anyString());
    }

    @Test
    void cancelByRestaurant_pickedUp_isConflict() {
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(order(TransactionStatus.PICKED_UP)));

        assertThatThrownBy(() -> transactionService.cancelByRestaurant("o1", new CancelRequest("x"), RESTAURANT))
                .isInstanceOf(ConflictException.class);
        verifyNoInteractions(paymentService);
    }

    @Test
    void cancelByRestaurant_anotherRestaurant_isForbidden() {
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(paidOrder()));

        assertThatThrownBy(() -> transactionService.cancelByRestaurant("o1", new CancelRequest("x"), "other"))
                .isInstanceOf(ForbiddenException.class);
    }

    // -- markPaid (webhook) --

    @Test
    void markPaid_pendingOrder_becomesPaid() {
        Transaction order = order(TransactionStatus.PENDING_PAYMENT);
        stubTransaction(order);
        Notification newOrder = new Notification();
        when(orderNotifications.recordNewOrder(tx, order)).thenReturn(newOrder);

        transactionService.markPaid("o1", PAYMENT, TOTAL, "cad");

        verify(orderNotifications).pushNewOrder(newOrder);
        verify(orderNotifications).orderConfirmed(order);
        assertThat(order.getStatus()).isEqualTo(TransactionStatus.PAID);
        assertThat(order.getPaidAt()).isNotNull();
        //The pickup window starts with the payment: pickupEnd = paidAt + 30m (no latest pickup on this order)
        assertThat(order.getPickupEnd().getSeconds() - order.getPaidAt().getSeconds()).isEqualTo(30 * 60);
        assertThat(order.getStripePaymentIntentId()).isEqualTo(PAYMENT);
        verify(transactionRepository).save(tx, order);
    }

    @Test
    void markPaid_foodExpiresBeforeTheWindowEnds_pickupEndsAtTheExpiry() {
        Transaction order = order(TransactionStatus.PENDING_PAYMENT);
        com.google.cloud.Timestamp latestPickup = timestampIn(20 * 60); //expires in 20 minutes
        order.setPickupEnd(latestPickup);
        stubTransaction(order);

        transactionService.markPaid("o1", PAYMENT, TOTAL, "cad");

        assertThat(order.getStatus()).isEqualTo(TransactionStatus.PAID);
        assertThat(order.getPickupEnd()).isEqualTo(latestPickup);
    }

    @Test
    void markPaid_repeatedEvent_changesNothing() {
        stubTransaction(paidOrder());

        transactionService.markPaid("o1", PAYMENT, TOTAL, "cad");

        verifyNoInteractions(orderNotifications); //nobody is notified twice

        verify(transactionRepository, never()).save(eq(tx), any(Transaction.class));
    }

    @Test
    void markPaid_wrongAmount_isNotMarkedPaid() {
        Transaction order = order(TransactionStatus.PENDING_PAYMENT);
        stubTransaction(order);

        transactionService.markPaid("o1", PAYMENT, 1, "cad");

        assertThat(order.getStatus()).isEqualTo(TransactionStatus.PENDING_PAYMENT);
        verify(transactionRepository, never()).save(eq(tx), any(Transaction.class));
        verifyNoInteractions(orderNotifications);
    }

    @Test
    void markPaid_orderAlreadyCancelled_refundsThePayment() {
        Transaction order = order(TransactionStatus.CANCELLED);
        stubTransaction(order);
        lenient().when(transactionRepository.save(any(Transaction.class))).thenAnswer(invocation -> invocation.getArgument(0));

        transactionService.markPaid("o1", PAYMENT, TOTAL, "cad");

        assertThat(order.getStatus()).isEqualTo(TransactionStatus.CANCELLED);
        verify(paymentService).refund(PAYMENT, TOTAL, "cancel-o1");
        assertThat(order.getRefundedAmount()).isEqualTo(TOTAL);
        verify(orderNotifications).latePaymentRefunded(order);
        verify(orderNotifications, never()).pushNewOrder(any()); //the restaurant has nothing to prepare
    }

    // -- scheduled jobs --

    @Test
    void expireUnpaidOrders_cancelsOnlyOrdersPastTheTimeout() {
        Transaction old = order(TransactionStatus.PENDING_PAYMENT);
        old.setCreatedAt(timestampIn(-20 * 60)); //20 min ago, timeout is 15
        Transaction recent = order(TransactionStatus.PENDING_PAYMENT);
        recent.setId("o2");
        recent.setCreatedAt(timestampIn(-5 * 60));
        when(transactionRepository.findAllByStatus(TransactionStatus.PENDING_PAYMENT)).thenReturn(List.of(old, recent));
        stubTransaction(old);

        assertThat(transactionService.expireUnpaidOrders()).isEqualTo(1);
        assertThat(old.getStatus()).isEqualTo(TransactionStatus.CANCELLED);
        assertThat(recent.getStatus()).isEqualTo(TransactionStatus.PENDING_PAYMENT);
        verify(orderNotifications).notPaidInTime(old);
        verifyNoMoreInteractions(orderNotifications);
    }

    @Test
    void expireUnpaidOrders_skipsOrdersBeingPaid() {
        Transaction old = order(TransactionStatus.PENDING_PAYMENT);
        old.setCreatedAt(timestampIn(-20 * 60));
        old.setStripePaymentIntentId(PAYMENT);
        when(transactionRepository.findAllByStatus(TransactionStatus.PENDING_PAYMENT)).thenReturn(List.of(old));
        when(paymentService.cancelPaymentIntent(PAYMENT)).thenReturn(false);

        assertThat(transactionService.expireUnpaidOrders()).isZero();
        verify(transactionRepository, never()).runInTransaction(any());
    }

    @Test
    void markNoShows_paidOrdersPastPickupEnd_becomeNoShow_withoutRefundOrStock() {
        Transaction late = paidOrder();
        late.setPickupEnd(timestampIn(-60));
        Transaction onTime = paidOrder();
        onTime.setId("o2");
        onTime.setPickupEnd(timestampIn(3600));
        when(transactionRepository.findAllByStatus(TransactionStatus.PAID)).thenReturn(List.of(late, onTime));
        stubTransaction(late);

        assertThat(transactionService.markNoShows()).isEqualTo(1);
        assertThat(late.getStatus()).isEqualTo(TransactionStatus.NO_SHOW);
        assertThat(onTime.getStatus()).isEqualTo(TransactionStatus.PAID);
        verifyNoInteractions(paymentService, postingRepository);
        verify(orderNotifications).notPickedUp(late);
        verifyNoMoreInteractions(orderNotifications);
    }

    @Test
    void remindPickups_onlyOrdersClosingSoon_thatWerentJustPaid() {
        Transaction closingSoon = paidOrder();
        closingSoon.setPaidAt(timestampIn(-2 * 3600));
        closingSoon.setPickupEnd(timestampIn(20 * 60));
        Transaction later = paidOrder();
        later.setPickupEnd(timestampIn(2 * 3600));
        Transaction justPaid = paidOrder();
        justPaid.setPaidAt(timestampIn(-60)); //paid when pickup was already closing
        justPaid.setPickupEnd(timestampIn(20 * 60));
        Transaction closed = paidOrder();
        closed.setPaidAt(timestampIn(-2 * 3600));
        closed.setPickupEnd(timestampIn(-60)); //markNoShows handles it
        when(transactionRepository.findAllByStatus(TransactionStatus.PAID))
                .thenReturn(List.of(closingSoon, later, justPaid, closed));

        transactionService.remindPickups();

        verify(orderNotifications).pickupEndingSoon(closingSoon);
        verifyNoMoreInteractions(orderNotifications);
    }

    @Test
    void retryMissingRefunds_refundsOnlyPaidCancelledOrdersNotYetRefunded() {
        Transaction owed = paidOrder();
        owed.setStatus(TransactionStatus.CANCELLED);
        Transaction neverPaid = order(TransactionStatus.CANCELLED);
        neverPaid.setId("o2");
        when(transactionRepository.findAllByStatus(TransactionStatus.CANCELLED)).thenReturn(List.of(owed, neverPaid));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(transactionService.retryMissingRefunds()).isEqualTo(1);
        verify(paymentService).refund(PAYMENT, TOTAL, "cancel-o1");
    }


    /** Help function: runInTransaction runs the service's lambda with the mock transaction, which finds this order */
    private void stubTransaction(Transaction order) {
        when(transactionRepository.runInTransaction(any())).thenAnswer(invocation -> {
            com.google.cloud.firestore.Transaction.Function<?> work = invocation.getArgument(0);
            return work.updateCallback(tx);
        });
        //lenient: findById(tx, ...) isn't reached by every test that uses this stub
        lenient().when(transactionRepository.findById(tx, order.getId())).thenReturn(Optional.of(order));
    }

    /** Help function: order o1 of CLIENT at RESTAURANT, 2 units of posting p1, pickup code 123456, total TOTAL */
    private static Transaction order(TransactionStatus status) {
        Transaction order = new Transaction();
        order.setId("o1");
        order.setClientId(CLIENT);
        order.setRestaurantId(RESTAURANT);
        order.setStatus(status);
        order.setPickupCode("123456");
        order.setTotal(TOTAL);
        //@AllArgsConstructor order: (postingId, foodItemId, itemName, unitPrice, originalPrice, quantity)
        order.setItems(new ArrayList<>(List.of(new TransactionItem("p1", "food-p1", "Food", 500, 1000, 2))));
        return order;
    }

    /** Help function: order() already paid through Stripe (PAID, paidAt and the PaymentIntent id set) */
    private static Transaction paidOrder() {
        Transaction order = order(TransactionStatus.PAID);
        order.setStripePaymentIntentId(PAYMENT);
        order.setPaidAt(timestampIn(-600));
        return order;
    }

    /** Help function: posting p1, sold out by the order's 2 units */
    private static Posting soldOutPosting() {
        Posting posting = activePosting("p1", "branch-1", 0, null);
        posting.setStatus(Posting.PostingStatus.SOLD_OUT);
        return posting;
    }

    /** Help function: the Stripe PaymentIntent PAYMENT, as Stripe would return it */
    private static PaymentIntent paymentIntent(String status) {
        PaymentIntent paymentIntent = new PaymentIntent();
        paymentIntent.setId(PAYMENT);
        paymentIntent.setClientSecret("secret_123");
        paymentIntent.setStatus(status);
        return paymentIntent;
    }
}
