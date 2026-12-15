package com.shayanalejandra.nouri.controller.catalogue;

import java.net.URI;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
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
    @GetMapping
    public List<PostingResponse> getMyPostings(@AuthenticationPrincipal Jwt token) {
        return postingService.getPostingsByResId(token.getSubject());
    }

    /** Client: a branch's active postings. */
    @GetMapping("/branch/{branchId}")
    public List<PostingResponse> getActivePostingsByBranch(@PathVariable String branchId) {
        return postingService.getActivePostingsByBranchId(branchId);
    }

    /** 201 Created, as a DRAFT. */
    @PostMapping
    public ResponseEntity<PostingResponse> createPosting(@AuthenticationPrincipal Jwt token,
                                                         @Valid @RequestBody PostingRequest request) {
        PostingResponse created = postingService.createPosting(request, token.getSubject());
        return ResponseEntity.created(URI.create("/api/postings/" + created.id())).body(created);
    }

    /** Only DRAFT postings can be edited (409 otherwise). */
    @PutMapping("/{id}")
    public PostingResponse updatePosting(@AuthenticationPrincipal Jwt token, @PathVariable String id,
                                         @Valid @RequestBody PostingRequest request) {
        return postingService.updatePosting(id, request, token.getSubject());
    }

    /** DRAFT -> ACTIVE: copies the food, restaurant and branch data in. 403 if the restaurant isn't approved. */
    @PatchMapping("/{id}/publish")
    public PostingResponse publishPosting(@AuthenticationPrincipal Jwt token, @PathVariable String id) {
        return postingService.publishPosting(id, token.getSubject());
    }

    /** DRAFT or ACTIVE -> CANCELLED. 409 from any other status. */
    @PatchMapping("/{id}/cancel")
    public PostingResponse cancelPosting(@AuthenticationPrincipal Jwt token, @PathVariable String id) {
        return postingService.cancelPosting(id, token.getSubject());
    }
}
