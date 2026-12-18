package com.shayanalejandra.nouri.service.feedback;

import java.util.List;

import org.springframework.stereotype.Service;

import com.shayanalejandra.nouri.dto.review.ReviewReplyRequest;
import com.shayanalejandra.nouri.dto.review.ReviewRequest;
import com.shayanalejandra.nouri.dto.review.ReviewResponse;
import com.shayanalejandra.nouri.entity.feedback.Review;
import com.shayanalejandra.nouri.entity.notification.Notification.NotificationType;
import com.shayanalejandra.nouri.entity.notification.NotificationTarget;
import com.shayanalejandra.nouri.entity.notification.NotificationTarget.TargetType;
import com.shayanalejandra.nouri.entity.order.Transaction;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.DocumentAlreadyExistsException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.security.Ownership;
import com.shayanalejandra.nouri.repository.feedback.ReviewRepository;
import com.shayanalejandra.nouri.repository.order.TransactionRepository;
import com.shayanalejandra.nouri.service.notification.NotificationService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Reviews (reviews/{transactionId}): a client rates an order it picked up, once per transaction.
 * The restaurant can reply; an admin can hide a review (HIDDEN) or show it again (VISIBLE).
 * Transactions are only read here, so TransactionRepository is used directly
 * (TransactionService holds the rules for changing them).
 * A restaurant's document id is its owner's uid, so "this restaurant's review" = review.restaurantId equals the caller's uid.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReviewService {

    private final ReviewRepository reviewRepository;
    private final TransactionRepository transactionRepository;
    private final NotificationService notificationService;

    /**
     * Creates the review of a picked-up order.
     * Fails if the transaction doesn't exist (404), isn't the client's (403),
     * wasn't picked up (409) or already has a review (409)
     */
    public ReviewResponse createReview(String clientId, ReviewRequest request) {
        Transaction transaction = transactionRepository.findById(request.transactionId())
                .orElseThrow(() -> new NotFoundException("Transaction not found"));

        Ownership.requireClient(transaction.getClientId(), clientId, "transaction");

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
            Review saved = reviewRepository.create(transaction.getId(), review);
            log.info("Review {} ({}/5) left by client {} for restaurant {}", transaction.getId(), request.score(),
                    clientId, transaction.getRestaurantId());

            notificationService.notifyOnce(saved.getId(), saved.getRestaurantId(), NotificationType.NEW_REVIEW,
                    "New review", saved.getScore() + "/5: " + saved.getLabel(),
                    new NotificationTarget(TargetType.REVIEW, saved.getId()));
            return ReviewResponse.from(saved);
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

    /** Admin: a restaurant's reviews in every status, so a HIDDEN review can still be read and shown again. */
    public List<ReviewResponse> getAllReviewsByRestaurantId(String restaurantId) {
        return reviewRepository.findAllByRestaurantId(restaurantId).stream()
                .map(ReviewResponse::from)
                .toList();
    }

    /**
     * The caller's own reviews, in any status: the app uses their transactionId to hide
     * "Review" on orders already reviewed.
     */
    public List<ReviewResponse> getMyReviews(String clientId) {
        return reviewRepository.findAllByClientId(clientId).stream()
                .map(ReviewResponse::from)
                .toList();
    }

    /** The restaurant answers one of its reviews (replaces any previous reply). 403 if it's another restaurant's. */
    public ReviewResponse replyToReview(String reviewId, ReviewReplyRequest request, String restaurantId) {
        Review review = findReview(reviewId);

        Ownership.requireRestaurant(review.getRestaurantId(), restaurantId, "review");

        review.setReply(request.reply());
        return ReviewResponse.from(reviewRepository.save(review));
    }

    /** Admin: hides a review (HIDDEN) or shows it again (VISIBLE). */
    public ReviewResponse setReviewStatus(String reviewId, Review.ReviewStatus status) {
        Review review = findReview(reviewId);
        review.setStatus(status);
        ReviewResponse response = ReviewResponse.from(reviewRepository.save(review));
        log.info("Review {} set to {} by an admin", reviewId, status);
        return response;
    }


    /** Help function: finds the review or 404 */
    private Review findReview(String reviewId) {
        return reviewRepository.findById(reviewId)
                .orElseThrow(() -> new NotFoundException("Review not found"));
    }
}
