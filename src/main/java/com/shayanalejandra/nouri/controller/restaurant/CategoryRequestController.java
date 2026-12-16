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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.shayanalejandra.nouri.dto.categoryRequest.CategoryApprovalRequest;
import com.shayanalejandra.nouri.dto.categoryRequest.CategoryRejectionRequest;
import com.shayanalejandra.nouri.dto.categoryRequest.CategoryRequestResponse;
import com.shayanalejandra.nouri.dto.categoryRequest.NewCategoryRequest;
import com.shayanalejandra.nouri.service.restaurant.CategoryRequestService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Category requests. Restaurants send them and see their own; admins see all of them and approve or reject.
 * The caller's id is always their uid from the verified token.
 * See FoodItemController for what each Spring annotation does.
 */
@RestController
@RequestMapping("/api/category-requests")
@RequiredArgsConstructor
public class CategoryRequestController {

    private final CategoryRequestService categoryRequestService;

    /** Restaurant: its own requests. */
    @GetMapping("/me")
    public List<CategoryRequestResponse> getMyRequests(@AuthenticationPrincipal Jwt token) {
        return categoryRequestService.getMyRequests(token.getSubject());
    }

    /** Admin: every request. */
    @GetMapping
    public List<CategoryRequestResponse> getAllRequests(@AuthenticationPrincipal Jwt token) {
        return categoryRequestService.getAllRequests(token.getSubject());
    }

    /** Restaurant: 201 Created, as PENDING. */
    @PostMapping
    public ResponseEntity<CategoryRequestResponse> createRequest(@AuthenticationPrincipal Jwt token,
                                                                 @Valid @RequestBody NewCategoryRequest request) {
        CategoryRequestResponse created = categoryRequestService.createRequest(token.getSubject(), request);
        return ResponseEntity.created(URI.create("/api/category-requests/" + created.id())).body(created);
    }

    /** Admin: PENDING -> APPROVED and creates the category/tag. Body can be {}. 409 if the name is taken. */
    @PatchMapping("/{id}/approve")
    public CategoryRequestResponse approveRequest(@AuthenticationPrincipal Jwt token, @PathVariable String id,
                                                  @RequestBody CategoryApprovalRequest request) {
        return categoryRequestService.approveRequest(token.getSubject(), id, request);
    }

    /** Admin: PENDING -> REJECTED, with { "adminNote": ... }. */
    @PatchMapping("/{id}/reject")
    public CategoryRequestResponse rejectRequest(@AuthenticationPrincipal Jwt token, @PathVariable String id,
                                                 @Valid @RequestBody CategoryRejectionRequest request) {
        return categoryRequestService.rejectRequest(token.getSubject(), id, request);
    }
}
