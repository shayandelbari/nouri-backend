package com.shayanalejandra.nouri.service.order;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Service;

import com.google.cloud.Timestamp;
import com.shayanalejandra.nouri.dto.transaction.TransactionResponse;
import com.shayanalejandra.nouri.entity.catalogue.Posting;
import com.shayanalejandra.nouri.entity.identity.User;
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
import com.shayanalejandra.nouri.service.identity.UserService;

import lombok.RequiredArgsConstructor;

/**
 * Checkout: turns the client's cart into an order (transactions/{id}) in ONE Firestore transaction:
 * re-checks and reserves the stock of every posting, creates the order with a snapshot of the prices,
 * and deletes the cart. If any check fails nothing is written, so stock is never oversold.
 * The order starts as PENDING_PAYMENT; the app then pays it with TransactionService.startPayment (Stripe),
 * and it must be paid within orders.payment-timeout or OrderScheduler cancels it and gives the stock back.
 * A client has one order at a time: checkout is refused while another order is PENDING_PAYMENT or PAID.
 */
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

    private final CartRepository cartRepository;
    private final PostingRepository postingRepository;
    private final TransactionRepository transactionRepository;
    private final BranchRepository branchRepository;
    private final UserService userService;

    /**
     * Places the order for the caller's cart.
     * Fails if the caller isn't a client with a profile (403), already has an unfinished order (409),
     * there's no cart (404) or any posting can't be bought in its quantity anymore (409)
     */
    public TransactionResponse checkout(String clientId) {
        userService.requireProfile(clientId, User.UserRole.CLIENT);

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
            Timestamp pickupEnd = null;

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

                //The order must be picked up before the earliest expiry date among its postings
                if (pickupEnd == null || posting.getExpiryDate().compareTo(pickupEnd) < 0) {
                    pickupEnd = posting.getExpiryDate();
                }

                //Reserve the stock; the last unit sold makes the posting SOLD_OUT
                posting.setInventory(posting.getInventory() - cartItem.getQuantity());
                if (posting.getInventory() == 0) {
                    posting.setStatus(Posting.PostingStatus.SOLD_OUT);
                }
            }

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
            order.setPickupEnd(pickupEnd);

            // -- writes (sent together when the transaction commits) --
            postings.values().forEach(posting -> postingRepository.save(tx, posting));
            cartRepository.deleteById(tx, clientId);
            return transactionRepository.save(tx, order);
        });

        //Read back after the commit to get createdAt filled in by Firestore
        Transaction saved = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new FirestoreAccessException("Order " + transactionId + " was not saved", null));
        return TransactionResponse.from(saved, true);
    }

    /** Help function: a random 6-digit code ("000000" to "999999") the client shows at pickup */
    private static String newPickupCode() {
        return String.format("%06d", RANDOM.nextInt(1_000_000));
    }
}
