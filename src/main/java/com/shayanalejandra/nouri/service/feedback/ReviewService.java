package com.shayanalejandra.nouri.service.feedback;

import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;

import com.shayanalejandra.nouri.dto.review.ReviewReplyRequest;
import com.shayanalejandra.nouri.dto.review.ReviewRequest;
import com.shayanalejandra.nouri.dto.review.ReviewResponse;
import com.shayanalejandra.nouri.entity.feedback.Review;
import com.shayanalejandra.nouri.entity.identity.User;
import com.shayanalejandra.nouri.entity.order.Transaction;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.DocumentAlreadyExistsException;
import com.shayanalejandra.nouri.exception.ForbiddenException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.feedback.ReviewRepository;
import com.shayanalejandra.nouri.repository.order.TransactionRepository;
import com.shayanalejandra.nouri.service.identity.UserService;

import lombok.RequiredArgsConstructor;

/**
 * Reviews (reviews/{transactionId}): a client rates an order it picked up, once per transaction.
 * The restaurant can reply; an admin can hide a review (HIDDEN) or show it again (VISIBLE).
 * Transactions are only read here, so TransactionRepository is used directly
 * (TransactionService holds the rules for changing them).
 * A restaurant's document id is its owner's uid, so "this restaurant's review" = review.restaurantId equals the caller's uid.
 */
@Service
@RequiredArgsConstructor
public class ReviewService {

    private final ReviewRepository reviewRepository;
    private final TransactionRepository transactionRepository;
    private final UserService userService;

    /**
     * Creates the review of a picked-up order.
     * Fails if the caller isn't a client (403), the transaction doesn't exist (404), isn't the client's (403),
     * wasn't picked up (409) or already has a review (409)
     */
    public ReviewResponse createReview(String clientId, ReviewRequest request) {
        userService.requireProfile(clientId, User.UserRole.CLIENT);

        Transaction transaction = transactionRepository.findById(request.transactionId())
                .orElseThrow(() -> new NotFoundException("Transaction not found"));

        if (!Objects.equals(transaction.getClientId(), clientId)) {
            throw new ForbiddenException("This transaction belongs to another client");
        }

        //Only an order the client actually received can be reviewed
        if (transaction.getStatus() != Transaction.TransactionStatus.PICKED_UP) {
            throw new ConflictException("Only picked-up orders can be reviewed");
        }

        Review review = new Review();
        review.setTransactionId(transaction.getId());
        review.setClientId(clientId);
        review.setRestaurantId(transaction.getRestaurantId()); //copied from the transaction, never sent by the client
        review.setBranchId(transaction.getBranchId());
        review.setLabel(request.label());
        review.setDescription(request.description());
        review.setScore(request.score());

        //create() refuses to overwrite an existing document -> DocumentAlreadyExistsException -> 409
        try {
            return ReviewResponse.from(reviewRepository.create(transaction.getId(), review));
        } catch (DocumentAlreadyExistsException e) {
            throw new ConflictException("This order has already been reviewed");
        }
    }

    /** What anyone sees on a restaurant's page: its VISIBLE reviews. */
    public List<ReviewResponse> getVisibleReviewsByRestaurantId(String restaurantId) {
        return reviewRepository.findAllByRestaurantIdAndStatus(restaurantId, Review.ReviewStatus.VISIBLE).stream()
                .map(ReviewResponse::from)
                .toList();
    }

    /** The restaurant answers one of its reviews (replaces any previous reply). 403 if it's another restaurant's. */
    public ReviewResponse replyToReview(String reviewId, ReviewReplyRequest request, String restaurantId) {
        Review review = findReview(reviewId);

        if (!Objects.equals(review.getRestaurantId(), restaurantId)) {
            throw new ForbiddenException("This review belongs to another restaurant");
        }

        review.setReply(request.reply());
        return ReviewResponse.from(reviewRepository.save(review));
    }

    /** Admin: hides a review (HIDDEN) or shows it again (VISIBLE). 403 for any other role. */
    public ReviewResponse setReviewStatus(String adminUid, String reviewId, Review.ReviewStatus status) {
        userService.requireRole(adminUid, User.UserRole.ADMIN);

        Review review = findReview(reviewId);
        review.setStatus(status);
        return ReviewResponse.from(reviewRepository.save(review));
    }


    /** Help function: finds the review or 404 */
    private Review findReview(String reviewId) {
        return reviewRepository.findById(reviewId)
                .orElseThrow(() -> new NotFoundException("Review not found"));
    }
}
