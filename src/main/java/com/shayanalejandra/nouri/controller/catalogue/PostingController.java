package com.shayanalejandra.nouri.controller.catalogue;

import java.net.URI;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.shayanalejandra.nouri.dto.posting.PostingRequest;
import com.shayanalejandra.nouri.dto.posting.PostingResponse;
import com.shayanalejandra.nouri.security.ClientOnly;
import com.shayanalejandra.nouri.security.CurrentUid;
import com.shayanalejandra.nouri.security.RestaurantOnly;
import com.shayanalejandra.nouri.service.catalogue.PostingService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Postings. The restaurant id is the caller's uid from the verified token,
 * so a restaurant can only change its own postings (403 for anyone else's).
 * See FoodItemController for what each Spring annotation does.
 */
@RestController
@RequestMapping("/api/postings")
@RequiredArgsConstructor
public class PostingController {

    private final PostingService postingService;

    /** Restaurant: all of its postings. */
    @RestaurantOnly
    @GetMapping
    public List<PostingResponse> getMyPostings(@CurrentUid String uid) {
        return postingService.getPostingsByResId(uid);
    }

    /** Client: every branch's active postings (not expired), ending soonest first. For the home feed. */
    @ClientOnly
    @GetMapping("/active")
    public List<PostingResponse> getActivePostings() {
        return postingService.getActivePostings();
    }

    /** Client: a branch's active postings. */
    @GetMapping("/branch/{branchId}")
    public List<PostingResponse> getActivePostingsByBranch(@PathVariable String branchId) {
        return postingService.getActivePostingsByBranchId(branchId);
    }

    /** 201 Created, as a DRAFT. */
    @RestaurantOnly
    @PostMapping
    public ResponseEntity<PostingResponse> createPosting(@CurrentUid String uid,
                                                         @Valid @RequestBody PostingRequest request) {
        PostingResponse created = postingService.createPosting(request, uid);
        return ResponseEntity.created(URI.create("/api/postings/" + created.id())).body(created);
    }

    /** Only DRAFT postings can be edited (409 otherwise). */
    @RestaurantOnly
    @PutMapping("/{id}")
    public PostingResponse updatePosting(@CurrentUid String uid, @PathVariable String id,
                                         @Valid @RequestBody PostingRequest request) {
        return postingService.updatePosting(id, request, uid);
    }

    /** DRAFT -> ACTIVE: copies the food, restaurant and branch data in. 403 if the restaurant isn't approved. */
    @RestaurantOnly
    @PatchMapping("/{id}/publish")
    public PostingResponse publishPosting(@CurrentUid String uid, @PathVariable String id) {
        return postingService.publishPosting(id, uid);
    }

    /** DRAFT or ACTIVE -> CANCELLED. 409 from any other status. */
    @RestaurantOnly
    @PatchMapping("/{id}/cancel")
    public PostingResponse cancelPosting(@CurrentUid String uid, @PathVariable String id) {
        return postingService.cancelPosting(id, uid);
    }
}
