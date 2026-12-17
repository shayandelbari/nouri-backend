package com.shayanalejandra.nouri.service.feedback;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.shayanalejandra.nouri.dto.review.ReviewRequest;
import com.shayanalejandra.nouri.entity.feedback.Review;
import com.shayanalejandra.nouri.entity.notification.Notification.NotificationType;
import com.shayanalejandra.nouri.entity.notification.NotificationTarget;
import com.shayanalejandra.nouri.entity.notification.NotificationTarget.TargetType;
import com.shayanalejandra.nouri.entity.order.Transaction;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.DocumentAlreadyExistsException;
import com.shayanalejandra.nouri.exception.ForbiddenException;
import com.shayanalejandra.nouri.repository.feedback.ReviewRepository;
import com.shayanalejandra.nouri.repository.order.TransactionRepository;
import com.shayanalejandra.nouri.service.identity.UserService;
import com.shayanalejandra.nouri.service.notification.NotificationService;

/** Unit tests for reviews: only your own picked-up order, and only once. */
@ExtendWith(MockitoExtension.class)
class ReviewServiceTest {

    private static final String CLIENT = "client-1";

    @Mock
    private ReviewRepository reviewRepository;
    @Mock
    private TransactionRepository transactionRepository;
    @Mock
    private UserService userService;
    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private ReviewService reviewService;

    private static final ReviewRequest REQUEST = new ReviewRequest("o1", "Great", null, 5);

    @Test
    void createReview_notPickedUp_isConflict() {
        when(transactionRepository.findById("o1")).thenReturn(Optional.of(order(CLIENT, Transaction.TransactionStatus.PAID)));

        assertThatThrownBy(() -> reviewService.createReview(CLIENT, REQUEST)).isInstanceOf(ConflictException.class);
        verify(reviewRepository, never()).create(any(), any());
    }

    @Test
    void createReview_anotherClientsOrder_isForbidden() {
        when(transactionRepository.findById("o1"))
                .thenReturn(Optional.of(order("other", Transaction.TransactionStatus.PICKED_UP)));

        assertThatThrownBy(() -> reviewService.createReview(CLIENT, REQUEST)).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void createReview_twice_isConflict() {
        when(transactionRepository.findById("o1"))
                .thenReturn(Optional.of(order(CLIENT, Transaction.TransactionStatus.PICKED_UP)));
        when(reviewRepository.create(eq("o1"), any(Review.class)))
                .thenThrow(new DocumentAlreadyExistsException("reviews/o1 already exists", null));

        assertThatThrownBy(() -> reviewService.createReview(CLIENT, REQUEST)).isInstanceOf(ConflictException.class);
        verifyNoInteractions(notificationService);
    }

    @Test
    void createReview_tellsTheRestaurant() {
        when(transactionRepository.findById("o1"))
                .thenReturn(Optional.of(order(CLIENT, Transaction.TransactionStatus.PICKED_UP)));
        when(reviewRepository.create(eq("o1"), any(Review.class))).thenAnswer(invocation -> {
            Review review = invocation.getArgument(1);
            review.setId("o1"); //what Firestore returns
            return review;
        });

        reviewService.createReview(CLIENT, REQUEST);

        verify(notificationService).notifyOnce("o1", "restaurant-1", NotificationType.NEW_REVIEW, "New review",
                "5/5: Great", new NotificationTarget(TargetType.REVIEW, "o1"));
    }


    /** Help function: order o1 of this client in this status */
    private static Transaction order(String clientId, Transaction.TransactionStatus status) {
        Transaction order = new Transaction();
        order.setId("o1");
        order.setClientId(clientId);
        order.setRestaurantId("restaurant-1");
        order.setStatus(status);
        return order;
    }
}
