package com.shayanalejandra.nouri.controller.restaurant;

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

import com.shayanalejandra.nouri.dto.branch.BranchRequest;
import com.shayanalejandra.nouri.dto.branch.BranchResponse;
import com.shayanalejandra.nouri.entity.restaurant.Branch;
import com.shayanalejandra.nouri.service.restaurant.BranchService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Branches. The restaurant id is the caller's uid from the verified token,
 * so a restaurant can only change its own branches (403 for anyone else's).
 * No DELETE: postings and orders point at branches, so they're CLOSED instead.
 * See FoodItemController for what each Spring annotation does.
 */
@RestController
@RequestMapping("/api/branches")
@RequiredArgsConstructor
public class BranchController {

    private final BranchService branchService;

    /** Owner: all of its branches. */
    @GetMapping("/me")
    public List<BranchResponse> getMyBranches(@AuthenticationPrincipal Jwt token) {
        return branchService.getMyBranches(token.getSubject());
    }

    /** Clients: an approved restaurant's branches (not CLOSED). */
    @GetMapping("/restaurant/{restaurantId}")
    public List<BranchResponse> getBranchesByRestaurant(@PathVariable String restaurantId) {
        return branchService.getBranchesByRestaurantId(restaurantId);
    }

    @GetMapping("/{id}")
    public BranchResponse getBranch(@PathVariable String id) {
        return branchService.getBranch(id);
    }

    /** Owner: 201 Created, as OPEN. 404 if the caller has no restaurant profile. */
    @PostMapping
    public ResponseEntity<BranchResponse> createBranch(@AuthenticationPrincipal Jwt token,
                                                       @Valid @RequestBody BranchRequest request) {
        BranchResponse created = branchService.createBranch(token.getSubject(), request);
        return ResponseEntity.created(URI.create("/api/branches/" + created.id())).body(created);
    }

    /** Owner: replaces name, location, phone and hours. */
    @PutMapping("/{id}")
    public BranchResponse updateBranch(@AuthenticationPrincipal Jwt token, @PathVariable String id,
                                       @Valid @RequestBody BranchRequest request) {
        return branchService.updateBranch(id, request, token.getSubject());
    }

    /** Owner: any status -> OPEN. */
    @PatchMapping("/{id}/open")
    public BranchResponse openBranch(@AuthenticationPrincipal Jwt token, @PathVariable String id) {
        return branchService.setBranchStatus(id, Branch.BranchStatus.OPEN, token.getSubject());
    }

    /** Owner: -> TEMPORARILY_CLOSED. 409 while it has draft or active postings. */
    @PatchMapping("/{id}/pause")
    public BranchResponse pauseBranch(@AuthenticationPrincipal Jwt token, @PathVariable String id) {
        return branchService.setBranchStatus(id, Branch.BranchStatus.TEMPORARILY_CLOSED, token.getSubject());
    }

    /** Owner: -> CLOSED (hidden from clients). 409 while it has draft or active postings. */
    @PatchMapping("/{id}/close")
    public BranchResponse closeBranch(@AuthenticationPrincipal Jwt token, @PathVariable String id) {
        return branchService.setBranchStatus(id, Branch.BranchStatus.CLOSED, token.getSubject());
    }
}
