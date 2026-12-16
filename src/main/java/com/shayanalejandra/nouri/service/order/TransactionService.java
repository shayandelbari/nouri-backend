package com.shayanalejandra.nouri.service.order;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Service;

import com.google.cloud.Timestamp;
import com.shayanalejandra.nouri.dto.transaction.PickupRequest;
import com.shayanalejandra.nouri.dto.transaction.TransactionResponse;
import com.shayanalejandra.nouri.entity.catalogue.Posting;
import com.shayanalejandra.nouri.entity.order.Transaction;
import com.shayanalejandra.nouri.entity.order.TransactionItem;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.ForbiddenException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.catalogue.PostingRepository;
import com.shayanalejandra.nouri.repository.order.TransactionRepository;

import lombok.RequiredArgsConstructor;

/**
 * Orders (transactions/{id}) after checkout: order history, pickup and cancellation.
 * Lifecycle: PENDING_PAYMENT -> PAID (Stripe, not built yet) -> PICKED_UP, or CANCELLED before payment.
 * REFUNDED and NO_SHOW come later with Stripe refunds and the scheduled no-show job.
 * A restaurant's id is its owner's uid, so "the restaurant's order" = transaction.restaurantId equals the caller's uid.
 */
@Service
@RequiredArgsConstructor
public class TransactionService {

    private final TransactionRepository transactionRepository;
    private final PostingRepository postingRepository;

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

    /**
     * Restaurant: PAID -> PICKED_UP, once the client shows the right pickup code.
     * Fails if it's another restaurant's order (403), it isn't PAID or the code is wrong (409)
     */
    public TransactionResponse confirmPickup(String transactionId, PickupRequest request, String restaurantId) {
        Transaction transaction = findTransaction(transactionId);

        if (!Objects.equals(transaction.getRestaurantId(), restaurantId)) {
            throw new ForbiddenException("This order belongs to another restaurant");
        }
        if (transaction.getStatus() != Transaction.TransactionStatus.PAID) {
            throw new ConflictException("Only paid orders can be picked up");
        }
        if (!Objects.equals(transaction.getPickupCode(), request.pickupCode())) {
            throw new ConflictException("Wrong pickup code");
        }

        transaction.setStatus(Transaction.TransactionStatus.PICKED_UP);
        transaction.setPickedUpAt(Timestamp.now());
        return TransactionResponse.from(transactionRepository.save(transaction), false);
    }

    /**
     * Client: cancels its own unpaid order (PENDING_PAYMENT -> CANCELLED) and gives the stock back,
     * in one Firestore transaction. Paid orders need a refund, which comes with Stripe.
     * Fails if it's another client's order (403) or it isn't PENDING_PAYMENT (409)
     */
    public TransactionResponse cancelOrder(String transactionId, String clientId) {

        transactionRepository.runInTransaction(tx -> {

            // -- reads --
            Transaction transaction = transactionRepository.findById(tx, transactionId)
                    .orElseThrow(() -> new NotFoundException("Order not found"));

            if (!Objects.equals(transaction.getClientId(), clientId)) {
                throw new ForbiddenException("This order belongs to another client");
            }

            //This is very important, because technically transactions can't be cancelled
            //but, if you confirm and haven't paid, you should be able to cancel it
            if (transaction.getStatus() != Transaction.TransactionStatus.PENDING_PAYMENT) {
                throw new ConflictException("Only unpaid orders can be cancelled");
            }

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

            transaction.setStatus(Transaction.TransactionStatus.CANCELLED);
            transaction.setCancelledAt(Timestamp.now());
            transaction.setCancellationReason("Cancelled by the client before payment");

            // -- writes --
            postings.values().forEach(posting -> postingRepository.save(tx, posting));
            return transactionRepository.save(tx, transaction);
        });

        return TransactionResponse.from(findTransaction(transactionId), true);
    }


    /** Help function: finds the order or 404 */
    private Transaction findTransaction(String transactionId) {
        return transactionRepository.findById(transactionId)
                .orElseThrow(() -> new NotFoundException("Order not found"));
    }
}
