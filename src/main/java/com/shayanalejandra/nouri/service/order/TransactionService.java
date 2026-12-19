package com.shayanalejandra.nouri.service.order;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

import org.springframework.stereotype.Service;

import com.google.cloud.Timestamp;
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
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.catalogue.PostingRepository;
import com.shayanalejandra.nouri.repository.order.TransactionRepository;
import com.shayanalejandra.nouri.security.Ownership;
import com.stripe.model.PaymentIntent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Orders (transactions/{id}) after checkout: order history, payment, pickup, cancellation (with refunds when paid).
 * A restaurant's id is its owner's uid, so "the restaurant's order" = transaction.restaurantId equals the caller's uid.
 *
 * Who can move an order to which status:
 *
 *   status change                       | who                         | method
 *   ------------------------------------|-----------------------------|------------------------------
 *   PENDING_PAYMENT -> PAID              | Stripe (webhook)            | markPaid
 *   PENDING_PAYMENT -> CANCELLED         | client (its own order)      | cancelOrder
 *   PENDING_PAYMENT -> CANCELLED         | system (payment timeout)    | expireUnpaidOrders
 *   PENDING_PAYMENT/PAID -> CANCELLED    | restaurant (its own order)  | cancelByRestaurant (PAID = full refund)
 *   PAID -> PICKED_UP                    | restaurant (with the code)  | confirmPickup
 *   PAID -> NO_SHOW                      | system (pickupEnd passed)   | markNoShows (no refund)
 *
 * PICKED_UP is final: the client paid and took the food, so nobody can cancel or refund it.
 *
 * A client can never cancel a PAID order. Every cancellation gives the stock back to the postings;
 * a NO_SHOW doesn't (the food has expired by then).
 * Stripe calls go through PaymentService; the order rules stay here.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TransactionService {

    private final TransactionRepository transactionRepository;
    private final PostingRepository postingRepository;
    private final PaymentService paymentService;
    private final OrderProperties orderProperties;
    private final StripeProperties stripeProperties;
    private final OrderNotifications orderNotifications;

    /** What markPaid's Firestore transaction returns: the order, and the notification saved with it (null if not PAID) */
    private record PaidOrder(Transaction transaction, Notification newOrder) {
    }

    // ------------------------------------------------------------------ reads

    /** Client: its order history, with pickup codes. */
    public List<TransactionResponse> getMyOrders(String clientId) {
        return transactionRepository.findAllByClientId(clientId).stream()
                .map(transaction -> TransactionResponse.from(transaction, true))
                .toList();
    }

    /** Restaurant: the orders placed at its branches, without pickup codes. */
    public List<TransactionResponse> getRestaurantOrders(String restaurantId) {
        return transactionRepository.findAllByRestaurantId(restaurantId).stream()
                .map(transaction -> TransactionResponse.from(transaction, false))
                .toList();
    }

    /**
     * One order, for the client who placed it (with pickup code) or the restaurant (without).
     * 403 for anyone else
     */
    public TransactionResponse getOrder(String transactionId, String uid) {
        Transaction transaction = findTransaction(transactionId);

        if (Objects.equals(transaction.getClientId(), uid)) {
            return TransactionResponse.from(transaction, true);
        }
        if (Objects.equals(transaction.getRestaurantId(), uid)) {
            return TransactionResponse.from(transaction, false);
        }
        throw new ForbiddenException("This order belongs to someone else");
    }

    // ------------------------------------------------------------------ client

    /**
     * Client: starts (or resumes) paying its PENDING_PAYMENT order. Returns the clientSecret the app
     * hands to Stripe's payment sheet. The first call creates the Stripe PaymentIntent and stores its id;
     * later calls (app closed, card refused, retry) reuse it, so one order never has two payments.
     * The order becomes PAID only when Stripe confirms it (markPaid, via the webhook), never from the app.
     * Fails if it's another client's order (403) or it isn't PENDING_PAYMENT (409)
     */
    public PaymentResponse startPayment(String transactionId, String clientId) {
        Transaction transaction = findTransaction(transactionId);
        Ownership.requireClient(transaction.getClientId(), clientId, "order");
        requireStatus(transaction, TransactionStatus.PENDING_PAYMENT, "This order can't be paid anymore");
        requireTimeToPickUp(transaction);

        PaymentIntent paymentIntent;
        if (transaction.getStripePaymentIntentId() != null) {
            paymentIntent = paymentService.retrievePaymentIntent(transaction.getStripePaymentIntentId());
        } else {
            //Same order = same idempotency key, so two calls at once still get the same PaymentIntent
            paymentIntent = paymentService.createPaymentIntent(transaction);
            String paymentIntentId = paymentIntent.getId();

            transactionRepository.runInTransaction(tx -> {
                Transaction current = transactionRepository.findById(tx, transactionId)
                        .orElseThrow(() -> new NotFoundException("Order not found"));
                //The payment timeout may have cancelled it in the meantime
                requireStatus(current, TransactionStatus.PENDING_PAYMENT, "This order can't be paid anymore");
                current.setStripePaymentIntentId(paymentIntentId);
                return transactionRepository.save(tx, current);
            });
            //Only the PaymentIntent id: the clientSecret lets anyone pay, so it's never logged
            log.info("Order {} payment started (Stripe payment {})", transactionId, paymentIntentId);
        }

        return new PaymentResponse(transactionId, paymentIntent.getClientSecret(),
                transaction.getTotal(), stripeProperties.currency());
    }

    /**
     * Client: cancels its own unpaid order (PENDING_PAYMENT -> CANCELLED) and gives the stock back.
     * A client can never cancel a PAID order (only the restaurant can, see cancelByRestaurant).
     * The Stripe payment is cancelled first, so the client can't pay for a cancelled order;
     * if Stripe is already processing the payment, it's too late to cancel (409).
     * Fails if it's another client's order (403) or it isn't PENDING_PAYMENT (409)
     */
    public TransactionResponse cancelOrder(String transactionId, String clientId) {
        Transaction transaction = findTransaction(transactionId);
        requireClientCanCancel(transaction, clientId);

        if (transaction.getStripePaymentIntentId() != null
                && !paymentService.cancelPaymentIntent(transaction.getStripePaymentIntentId())) {
            throw new ConflictException("Your payment is already being processed, so the order can't be cancelled");
        }

        //Checked again inside the Firestore transaction: the order may have changed since it was read above
        Transaction cancelled = cancelWithStockBack(transactionId,
                current -> requireClientCanCancel(current, clientId),
                "Cancelled by the client before payment");
        log.info("Order {} cancelled by client {}", transactionId, clientId);
        return TransactionResponse.from(cancelled, true);
    }

    // ------------------------------------------------------------------ restaurant

    /**
     * Restaurant: PAID -> PICKED_UP, once the client shows the right pickup code.
     * Fails if it's another restaurant's order (403), it isn't PAID or the code is wrong (409)
     */
    public TransactionResponse confirmPickup(String transactionId, PickupRequest request, String restaurantId) {
        Transaction transaction = findTransaction(transactionId);

        Ownership.requireRestaurant(transaction.getRestaurantId(), restaurantId, "order");
        requireStatus(transaction, TransactionStatus.PAID, "Only paid orders can be picked up");
        if (!Objects.equals(transaction.getPickupCode(), request.pickupCode())) {
            throw new ConflictException("Wrong pickup code");
        }

        transaction.setStatus(TransactionStatus.PICKED_UP);
        transaction.setPickedUpAt(Timestamp.now());
        TransactionResponse response = TransactionResponse.from(transactionRepository.save(transaction), false);
        //Never log the pickup code itself: it's what proves the client is the one picking up
        log.info("Order {} picked up (restaurant {})", transactionId, restaurantId);
        orderNotifications.pickedUp(transaction);
        orderNotifications.refreshRestaurant(transaction);
        return response;
    }

    /**
     * Restaurant: cancels one of its orders at any time before pickup (PENDING_PAYMENT or PAID -> CANCELLED),
     * e.g. the food is gone. The stock goes back to the postings, and a PAID order is refunded in full.
     * An unpaid order's Stripe payment is cancelled; if the client was paying at that moment, the webhook
     * refunds that payment when it arrives (markPaid on a CANCELLED order).
     * Fails if it's another restaurant's order (403) or it's no longer open (409)
     */
    public TransactionResponse cancelByRestaurant(String transactionId, CancelRequest request, String restaurantId) {
        Transaction transaction = findTransaction(transactionId);
        requireRestaurantCanCancel(transaction, restaurantId);
        TransactionStatus previous = transaction.getStatus(); //for the log line: PENDING_PAYMENT or PAID

        if (transaction.getStatus() == TransactionStatus.PENDING_PAYMENT
                && transaction.getStripePaymentIntentId() != null) {
            paymentService.cancelPaymentIntent(transaction.getStripePaymentIntentId());
        }

        Transaction cancelled = cancelWithStockBack(transactionId,
                current -> requireRestaurantCanCancel(current, restaurantId),
                "Cancelled by the restaurant: " + request.reason());
        //The reason is free text typed by the restaurant, so it stays out of the logs (it's saved on the order)
        log.info("Order {} cancelled by restaurant {} (was {})", transactionId, restaurantId, previous);
        orderNotifications.cancelledByRestaurant(cancelled, request.reason());

        //paidAt is only set by markPaid, so it tells whether there is money to give back
        if (cancelled.getPaidAt() != null) {
            try {
                cancelled = refundCancelledOrder(cancelled);
            } catch (RuntimeException e) {
                //The order is cancelled either way; retryMissingRefunds refunds it once Stripe answers again
                log.error("Refund of order {} failed, it will be retried", transactionId, e);
            }
        }
        orderNotifications.refreshRestaurant(cancelled);
        return TransactionResponse.from(cancelled, false);
    }

    // ------------------------------------------------------------------ system (webhook + OrderScheduler)

    /**
     * Stripe webhook: the order's payment succeeded. PENDING_PAYMENT -> PAID.
     * Stripe can send the same event more than once, so an order that's already PAID is left as it is.
     * If the order was cancelled meanwhile (timeout, restaurant), the payment is recorded and refunded right away.
     * amount/currency come from Stripe and must match the order, otherwise the order isn't marked as paid.
     * The restaurant's "New order" notification is saved in the same Firestore transaction as PAID. If it were saved
     * afterwards and the server stopped in between, Stripe's repeated event would be ignored (paidAt is set)
     * and the restaurant would never hear about the order.
     */
    public void markPaid(String transactionId, String paymentIntentId, long amount, String currency) {
        PaidOrder updated = transactionRepository.runInTransaction(tx -> {
            Transaction transaction = transactionRepository.findById(tx, transactionId).orElse(null);
            if (transaction == null) {
                log.error("Stripe payment {} is for order {}, which doesn't exist", paymentIntentId, transactionId);
                return null;
            }
            if (transaction.getPaidAt() != null) {
                return null; //already recorded: a repeated event
            }
            if (amount != transaction.getTotal() || !stripeProperties.currency().equalsIgnoreCase(currency)) {
                log.error("Stripe payment {} ({} {}) doesn't match order {} ({} {})", paymentIntentId, amount,
                        currency, transactionId, transaction.getTotal(), stripeProperties.currency());
                return null;
            }

            transaction.setStripePaymentIntentId(paymentIntentId);
            Timestamp paidAt = Timestamp.now();
            transaction.setPaidAt(paidAt);
            Notification newOrder = null;
            if (transaction.getStatus() == TransactionStatus.PENDING_PAYMENT) {
                transaction.setStatus(TransactionStatus.PAID);
                //The pickup window starts now: orders.pickup-window (30m), or until the latest pickup if sooner
                transaction.setPickupEnd(pickupEndFrom(paidAt, transaction.getPickupEnd()));
                newOrder = orderNotifications.recordNewOrder(tx, transaction);
            }
            transactionRepository.save(tx, transaction);
            return new PaidOrder(transaction, newOrder);
        });

        if (updated == null) {
            return;
        }
        Transaction order = updated.transaction();

        if (order.getStatus() == TransactionStatus.PAID) {
            log.info("Order {} paid (Stripe payment {})", transactionId, paymentIntentId);
            orderNotifications.pushNewOrder(updated.newOrder());
            orderNotifications.orderConfirmed(order);
        }

        //Paid after it was cancelled: the client gets the money back
        if (order.getStatus() == TransactionStatus.CANCELLED) {
            log.warn("Order {} was paid after it was cancelled: refunding it", transactionId);
            orderNotifications.latePaymentRefunded(order);
            try {
                refundCancelledOrder(order);
            } catch (RuntimeException e) {
                //The payment is recorded (paidAt), so retryMissingRefunds will refund it later.
                //Not rethrown: the webhook must still answer 200, or Stripe resends an event we've already handled
                log.error("Refund of order {} failed, it will be retried", transactionId, e);
            }
        }
    }

    /**
     * OrderScheduler: cancels the PENDING_PAYMENT orders older than orders.payment-timeout and gives their stock back.
     * An order whose payment Stripe is already processing is skipped: the webhook will mark it PAID.
     * Returns how many orders were cancelled. One failing order doesn't stop the others.
     */
    public int expireUnpaidOrders() {
        Instant deadline = Instant.now().minus(orderProperties.paymentTimeout());
        int cancelled = 0;

        for (Transaction transaction : transactionRepository.findAllByStatus(TransactionStatus.PENDING_PAYMENT)) {
            if (transaction.getCreatedAt() == null || !toInstant(transaction.getCreatedAt()).isBefore(deadline)) {
                continue; //still has time to pay
            }
            try {
                if (transaction.getStripePaymentIntentId() != null
                        && !paymentService.cancelPaymentIntent(transaction.getStripePaymentIntentId())) {
                    continue; //being paid right now
                }
                Transaction expired = cancelWithStockBack(transaction.getId(),
                        current -> requireStatus(current, TransactionStatus.PENDING_PAYMENT, "No longer unpaid"),
                        "Not paid within " + orderProperties.paymentTimeout().toMinutes() + " minutes");
                log.info("Order {} cancelled: not paid in time", transaction.getId());
                orderNotifications.notPaidInTime(expired);
                cancelled++;
            } catch (RuntimeException e) {
                log.error("Could not expire unpaid order {}", transaction.getId(), e);
            }
        }
        return cancelled;
    }

    /**
     * OrderScheduler: PAID orders whose pickupEnd has passed become NO_SHOW. No refund and no stock back
     * (the restaurant held the food, which has expired by now). Returns how many orders were marked.
     */
    public int markNoShows() {
        Instant now = Instant.now();
        int marked = 0;

        for (Transaction transaction : transactionRepository.findAllByStatus(TransactionStatus.PAID)) {
            if (transaction.getPickupEnd() == null || !toInstant(transaction.getPickupEnd()).isBefore(now)) {
                continue;
            }
            try {
                Transaction noShow = transactionRepository.runInTransaction(tx -> {
                    Transaction current = transactionRepository.findById(tx, transaction.getId())
                            .orElseThrow(() -> new NotFoundException("Order not found"));
                    //Picked up or cancelled since the query
                    requireStatus(current, TransactionStatus.PAID, "No longer paid");
                    current.setStatus(TransactionStatus.NO_SHOW);
                    transactionRepository.save(tx, current);
                    return current;
                });
                log.info("Order {} marked as no-show", transaction.getId());
                orderNotifications.notPickedUp(noShow);
                marked++;
            } catch (RuntimeException e) {
                log.error("Could not mark order {} as no-show", transaction.getId(), e);
            }
        }
        return marked;
    }

    /**
     * OrderScheduler: reminds the clients of PAID orders whose pickup closes within orders.pickup-reminder.
     * Runs every minute, but each order is only reminded once (OrderNotifications.pickupEndingSoon).
     * An order paid within that time is skipped: its client has just been told the deadline ("Order confirmed").
     */
    public void remindPickups() {
        Instant now = Instant.now();

        for (Transaction transaction : transactionRepository.findAllByStatus(TransactionStatus.PAID)) {
            if (transaction.getPickupEnd() == null || transaction.getPaidAt() == null) {
                continue;
            }
            Instant pickupEnd = toInstant(transaction.getPickupEnd());
            Instant remindFrom = pickupEnd.minus(orderProperties.pickupReminder());

            boolean closingSoon = !now.isBefore(remindFrom) && now.isBefore(pickupEnd);
            boolean paidBefore = toInstant(transaction.getPaidAt()).isBefore(remindFrom);
            if (closingSoon && paidBefore) {
                orderNotifications.pickupEndingSoon(transaction);
            }
        }
    }

    /**
     * OrderScheduler: retries the refunds that failed (Stripe was down when a paid order was cancelled).
     * Those orders are CANCELLED, have paidAt, and refundedAmount is still 0. Returns how many were refunded.
     */
    public int retryMissingRefunds() {
        int refunded = 0;

        for (Transaction transaction : transactionRepository.findAllByStatus(TransactionStatus.CANCELLED)) {
            if (transaction.getPaidAt() == null || transaction.getRefundedAmount() > 0) {
                continue; //never paid, or already refunded
            }
            try {
                refundCancelledOrder(transaction);
                refunded++;
            } catch (RuntimeException e) {
                log.error("Refund of cancelled order {} failed again", transaction.getId(), e);
            }
        }
        return refunded;
    }

    // ------------------------------------------------------------------ help functions

    /**
     * Help function: an unpaid order's pickupEnd is its latest pickup (set by CheckoutService). 409 if paying now
     * would leave less than the minimum pickup window (15m) before it. Not cancelled here: the payment timeout does it.
     */
    private void requireTimeToPickUp(Transaction transaction) {
        if (transaction.getPickupEnd() == null) {
            return; //orders from before the pickup window existed
        }
        Instant latest = toInstant(transaction.getPickupEnd());
        if (Instant.now().plus(orderProperties.minPickupWindow()).isAfter(latest)) {
            throw new ConflictException("Too late to pay: there wouldn't be "
                    + orderProperties.minPickupWindow().toMinutes() + " minutes left to pick it up");
        }
    }

    /**
     * Help function: the deadline to pick up a paid order. paidAt + orders.pickup-window, or the latest pickup
     * (the food expires or the branch closes, set at checkout) when that comes first. latestPickup: null for
     * orders from before it existed.
     */
    private Timestamp pickupEndFrom(Timestamp paidAt, Timestamp latestPickup) {
        Instant end = toInstant(paidAt).plus(orderProperties.pickupWindow());
        if (latestPickup != null && toInstant(latestPickup).isBefore(end)) {
            return latestPickup;
        }
        return Timestamp.ofTimeSecondsAndNanos(end.getEpochSecond(), end.getNano());
    }

    /**
     * Help function: in one Firestore transaction, re-reads the order, runs requireAllowed on it (throws 403/409
     * if it can't be cancelled anymore), gives the stock back and marks it CANCELLED. Returns the cancelled order
     */
    private Transaction cancelWithStockBack(String transactionId, Consumer<Transaction> requireAllowed, String reason) {
        return transactionRepository.runInTransaction(tx -> {

            // -- reads --
            Transaction transaction = transactionRepository.findById(tx, transactionId)
                    .orElseThrow(() -> new NotFoundException("Order not found"));
            requireAllowed.accept(transaction);

            Map<String, Posting> postings = postingRepository.findAllByIds(tx,
                    transaction.getItems().stream().map(TransactionItem::getPostingId).toList());

            // -- give the stock back --
            for (TransactionItem item : transaction.getItems()) {
                Posting posting = postings.get(item.getPostingId());
                if (posting == null) {
                    continue; //nothing to give back to
                }
                posting.setInventory(posting.getInventory() + item.getQuantity());
                //A posting that sold out because of this order can be bought again
                if (posting.getStatus() == Posting.PostingStatus.SOLD_OUT) {
                    posting.setStatus(Posting.PostingStatus.ACTIVE);
                }
            }

            transaction.setStatus(TransactionStatus.CANCELLED);
            transaction.setCancelledAt(Timestamp.now());
            transaction.setCancellationReason(reason);

            // -- writes --
            postings.values().forEach(posting -> postingRepository.save(tx, posting));
            transactionRepository.save(tx, transaction);
            return transaction;
        });
    }

    /**
     * Help function: refunds the full total of a cancelled, paid order and records it (refundedAmount).
     * The Stripe key "cancel-{id}" makes retries safe. If Stripe fails, the order stays CANCELLED with
     * refundedAmount 0, and retryMissingRefunds tries again later
     */
    private Transaction refundCancelledOrder(Transaction transaction) {
        paymentService.refund(transaction.getStripePaymentIntentId(), transaction.getTotal(),
                "cancel-" + transaction.getId());
        transaction.setRefundedAmount(transaction.getTotal());
        Transaction saved = transactionRepository.save(transaction);
        log.info("Order {} refunded ({} cents)", transaction.getId(), transaction.getTotal());
        return saved;
    }

    /** Help function: a client can only cancel its own order while it's unpaid (403 / 409) */
    private static void requireClientCanCancel(Transaction transaction, String clientId) {
        Ownership.requireClient(transaction.getClientId(), clientId, "order");
        requireStatus(transaction, TransactionStatus.PENDING_PAYMENT,
                "Only unpaid orders can be cancelled. Contact the restaurant about a paid order");
    }

    /** Help function: a restaurant can cancel its own order until it's picked up (403 / 409) */
    private static void requireRestaurantCanCancel(Transaction transaction, String restaurantId) {
        Ownership.requireRestaurant(transaction.getRestaurantId(), restaurantId, "order");
        if (transaction.getStatus() != TransactionStatus.PENDING_PAYMENT
                && transaction.getStatus() != TransactionStatus.PAID) {
            throw new ConflictException("Only orders that haven't been picked up or closed can be cancelled");
        }
    }

    /** Help function: 409 with this message unless the order is in this status */
    private static void requireStatus(Transaction transaction, TransactionStatus status, String message) {
        if (transaction.getStatus() != status) {
            throw new ConflictException(message);
        }
    }

    /** Help function: finds the order or 404 */
    private Transaction findTransaction(String transactionId) {
        return transactionRepository.findById(transactionId)
                .orElseThrow(() -> new NotFoundException("Order not found"));
    }

    /** Help function: Firestore's Timestamp -> java.time.Instant (same as TransactionResponse) */
    private static Instant toInstant(Timestamp ts) {
        return Instant.ofEpochSecond(ts.getSeconds(), ts.getNanos());
    }
}
