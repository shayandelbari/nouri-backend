package com.shayanalejandra.nouri.service.order;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Objects;

import org.springframework.stereotype.Service;

import com.google.cloud.Timestamp;
import com.shayanalejandra.nouri.config.OrderProperties;
import com.shayanalejandra.nouri.dto.transaction.TransactionResponse;
import com.shayanalejandra.nouri.entity.catalogue.Posting;
import com.shayanalejandra.nouri.entity.order.Cart;
import com.shayanalejandra.nouri.entity.order.CartItem;
import com.shayanalejandra.nouri.entity.order.Transaction;
import com.shayanalejandra.nouri.entity.order.TransactionItem;
import com.shayanalejandra.nouri.entity.restaurant.Branch;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.FirestoreAccessException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.catalogue.PostingRepository;
import com.shayanalejandra.nouri.repository.order.CartRepository;
import com.shayanalejandra.nouri.repository.order.TransactionRepository;
import com.shayanalejandra.nouri.repository.restaurant.BranchRepository;
import com.shayanalejandra.nouri.service.restaurant.BranchHours;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Checkout: turns the client's cart into an order (transactions/{id}) in ONE Firestore transaction:
 * re-checks and reserves the stock of every posting, creates the order with a snapshot of the prices,
 * and deletes the cart. If any check fails nothing is written, so stock is never oversold.
 * The order starts as PENDING_PAYMENT; the app then pays it with TransactionService.startPayment (Stripe),
 * and it must be paid within orders.payment-timeout or OrderScheduler cancels it and gives the stock back.
 * A client has one order at a time: checkout is refused while another order is PENDING_PAYMENT or PAID.
 * Pickup: once paid, the client has orders.pickup-window (30m) to pick it up, or less when the food expires or the
 * branch closes first (the latest pickup). Checkout is refused with less than orders.min-pickup-window (15m) left.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CheckoutService {

    //Quebec sales taxes on the subtotal
    private static final double GST_RATE = 0.05;
    private static final double QST_RATE = 0.09975;
    //Platform fee in cents. 0 until the amount is decided
    private static final long PLATFORM_FEE = 0;

    //SecureRandom: unpredictable numbers, so pickup codes can't be guessed
    private static final SecureRandom RANDOM = new SecureRandom();

    //"17:00" in the error message, in the restaurant's time (same zone as OrderNotifications)
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH).withZone(ZoneId.of("America/Montreal"));

    private final CartRepository cartRepository;
    private final PostingRepository postingRepository;
    private final TransactionRepository transactionRepository;
    private final BranchRepository branchRepository;
    private final OrderProperties orderProperties;

    /**
     * Places the order for the caller's cart.
     * Fails if the client already has an unfinished order (409),
     * there's no cart (404), any posting can't be bought in its quantity anymore (409),
     * or it's too late to pick it up in time (409, see requireTimeToPickUp)
     */
    public TransactionResponse checkout(String clientId) {
        //One order at a time (checked before the Firestore transaction: a double click still can't
        //create two orders, because the first checkout deletes the cart the second one needs)
        if (transactionRepository.existsOpenByClientId(clientId)) {
            throw new ConflictException("You already have an order in progress");
        }

        //Read outside the transaction: the cart's branch and its name don't need locking
        Cart currentCart = cartRepository.findById(clientId)
                .orElseThrow(() -> new NotFoundException("Your cart is empty"));
        String branchId = currentCart.getBranchId();
        Branch branch = branchRepository.findById(branchId)
                .orElseThrow(() -> new NotFoundException("Branch not found"));

        //Everything inside the lambda is one Firestore transaction. tx = that transaction, passed to each repository call
        String transactionId = transactionRepository.runInTransaction(tx -> {

            // -- reads (all reads must come before the first write) --
            //Read again inside the transaction: this copy is the one that's locked and checked
            Cart cart = cartRepository.findById(tx, clientId)
                    .filter(found -> found.getStatus() == Cart.CartStatus.ACTIVE)
                    .orElseThrow(() -> new NotFoundException("Your cart is empty"));

            //The cart may have been emptied and refilled at another branch since it was read above
            if (!Objects.equals(cart.getBranchId(), branchId)) {
                throw new ConflictException("Your cart changed while checking out. Please try again");
            }

            if (cart.getItems().isEmpty()) {
                throw new ConflictException("Your cart is empty");
            }

            Map<String, Posting> postings = postingRepository.findAllByIds(tx,
                    cart.getItems().stream().map(CartItem::getPostingId).toList());

            // -- checks + snapshot --
            List<TransactionItem> items = new ArrayList<>();
            long subtotal = 0;
            //The latest the order can be picked up: the earliest expiry among its postings, then the closing time
            Timestamp latestPickup = null;

            for (CartItem cartItem : cart.getItems()) {
                Posting posting = postings.get(cartItem.getPostingId());
                if (posting == null) {
                    throw new ConflictException("A posting in your cart no longer exists");
                }
                CartService.requireAvailable(posting, cartItem.getQuantity());

                //@AllArgsConstructor order: (postingId, foodItemId, itemName, unitPrice, originalPrice, quantity)
                items.add(new TransactionItem(posting.getId(), posting.getFoodItemId(), posting.getFoodName(),
                        posting.getPrice(), posting.getOriginalPrice(), cartItem.getQuantity()));
                subtotal += posting.getPrice() * cartItem.getQuantity();

                if (latestPickup == null || posting.getExpiryDate().compareTo(latestPickup) < 0) {
                    latestPickup = posting.getExpiryDate();
                }

                //Reserve the stock; the last unit sold makes the posting SOLD_OUT
                posting.setInventory(posting.getInventory() - cartItem.getQuantity());
                if (posting.getInventory() == 0) {
                    posting.setStatus(Posting.PostingStatus.SOLD_OUT);
                }
            }

            LatestPickup latest = requireTimeToPickUp(latestPickup, branch);

            //Math.round: taxes are rounded to the nearest cent
            long gst = Math.round(subtotal * GST_RATE);
            long qst = Math.round(subtotal * QST_RATE);

            Transaction order = new Transaction();
            order.setClientId(clientId);
            order.setRestaurantId(branch.getRestaurantId());
            order.setBranchId(branchId);
            order.setRestaurantName(branch.getRestaurantName()); //copied
            order.setBranchName(branch.getName()); //copied
            order.setItems(items);
            order.setSubtotal(subtotal);
            order.setGst(gst);
            order.setQst(qst);
            order.setPlatformFee(PLATFORM_FEE);
            order.setTotal(subtotal + gst + qst + PLATFORM_FEE);
            order.setStatus(Transaction.TransactionStatus.PENDING_PAYMENT);
            order.setPickupCode(newPickupCode());
            //Until it's paid, pickupEnd is the latest pickup: startPayment checks the window still fits before it.
            //Once paid, TransactionService.markPaid replaces it with paidAt + orders.pickup-window
            order.setPickupEnd(latest.time());
            order.setPickupLimit(latest.limit());

            // -- writes (sent together when the transaction commits) --
            postings.values().forEach(posting -> postingRepository.save(tx, posting));
            cartRepository.deleteById(tx, clientId);
            return transactionRepository.save(tx, order);
        });

        //Read back after the commit to get createdAt filled in by Firestore
        Transaction saved = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new FirestoreAccessException("Order " + transactionId + " was not saved", null));
        //Ids and the amount only: the pickup code stays out of the logs
        log.info("Order {} created by client {} at branch {} ({} cents)", transactionId, clientId, branchId,
                saved.getTotal());
        return TransactionResponse.from(saved, true);
    }

    /** The latest the order can be picked up, and what sets it (the food's expiry or the branch's closing time) */
    private record LatestPickup(Timestamp time, Transaction.PickupLimit limit) {
    }

    /**
     * Help function: the latest pickup (the earliest posting expiry, or the branch's closing time today if it's
     * sooner). 409 if less than the minimum pickup window (15m) is left before it: with a closing time at 17:00,
     * the last order is at 16:45. Shared with TransactionService.startPayment, through the order's pickupEnd.
     */
    private LatestPickup requireTimeToPickUp(Timestamp earliestExpiry, Branch branch) {
        Instant now = Instant.now();
        Instant latest = Instant.ofEpochSecond(earliestExpiry.getSeconds(), earliestExpiry.getNanos());
        Transaction.PickupLimit limit = Transaction.PickupLimit.POSTING_EXPIRY;
        Instant closes = BranchHours.closesToday(branch, now);
        if (closes != null && closes.isBefore(latest)) {
            latest = closes;
            limit = Transaction.PickupLimit.BRANCH_CLOSING;
        }
        if (now.plus(orderProperties.minPickupWindow()).isAfter(latest)) {
            throw new ConflictException("Too late to order here today: pickup ends at " + TIME.format(latest)
                    + " and orders must be placed at least "
                    + orderProperties.minPickupWindow().toMinutes() + " minutes before");
        }
        return new LatestPickup(Timestamp.ofTimeSecondsAndNanos(latest.getEpochSecond(), latest.getNano()), limit);
    }

    /** Help function: a random 6-digit code ("000000" to "999999") the client shows at pickup */
    private static String newPickupCode() {
        return String.format("%06d", RANDOM.nextInt(1_000_000));
    }
}
