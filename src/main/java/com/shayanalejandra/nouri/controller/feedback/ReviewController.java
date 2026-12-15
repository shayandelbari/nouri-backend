package com.shayanalejandra.nouri.controller.feedback;

import java.net.URI;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.shayanalejandra.nouri.dto.review.ReviewReplyRequest;
import com.shayanalejandra.nouri.dto.review.ReviewRequest;
import com.shayanalejandra.nouri.dto.review.ReviewResponse;
import com.shayanalejandra.nouri.entity.feedback.Review;
import com.shayanalejandra.nouri.service.feedback.ReviewService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Reviews. Clients write them, restaurants reply to their own, admins hide or show them.
 * The caller's id is always their uid from the verified token.
 * See FoodItemController for what each Spring annotation does.
 */
@RestController
@RequestMapping("/api/reviews")
@RequiredArgsConstructor
public class ReviewController {

    private final ReviewService reviewService;

    /** Anyone signed in: a restaurant's visible reviews. */
    @GetMapping("/restaurant/{restaurantId}")
    public List<ReviewResponse> getRestaurantReviews(@PathVariable String restaurantId) {
        return reviewService.getVisibleReviewsByRestaurantId(restaurantId);
    }

    /** Client: 201 Created. 409 if the order wasn't picked up or was already reviewed. */
    @PostMapping
    public ResponseEntity<ReviewResponse> createReview(@AuthenticationPrincipal Jwt token,
                                                       @Valid @RequestBody ReviewRequest request) {
        ReviewResponse created = reviewService.createReview(token.getSubject(), request);
        return ResponseEntity.created(URI.create("/api/reviews/" + created.id())).body(created);
    }

    /** Restaurant: reply to one of its reviews. 403 if it's another restaurant's. */
    @PatchMapping("/{id}/reply")
    public ReviewResponse replyToReview(@AuthenticationPrincipal Jwt token, @PathVariable String id,
                                        @Valid @RequestBody ReviewReplyRequest request) {
        return reviewService.replyToReview(id, request, token.getSubject());
    }

    /** Admin: VISIBLE -> HIDDEN. */
    @PatchMapping("/{id}/hide")
    public ReviewResponse hideReview(@AuthenticationPrincipal Jwt token, @PathVariable String id) {
        return reviewService.setReviewStatus(token.getSubject(), id, Review.ReviewStatus.HIDDEN);
    }

    /** Admin: HIDDEN -> VISIBLE. */
    @PatchMapping("/{id}/show")
    public ReviewResponse showReview(@AuthenticationPrincipal Jwt token, @PathVariable String id) {
        return reviewService.setReviewStatus(token.getSubject(), id, Review.ReviewStatus.VISIBLE);
    }
}
