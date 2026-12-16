package com.shayanalejandra.nouri.service.restaurant;

import java.util.List;

import org.springframework.stereotype.Service;

import com.shayanalejandra.nouri.dto.categoryRequest.CategoryApprovalRequest;
import com.shayanalejandra.nouri.dto.categoryRequest.CategoryRejectionRequest;
import com.shayanalejandra.nouri.dto.categoryRequest.CategoryRequestResponse;
import com.shayanalejandra.nouri.dto.categoryRequest.NewCategoryRequest;
import com.shayanalejandra.nouri.dto.foodCategory.FoodCategoryRequest;
import com.shayanalejandra.nouri.dto.foodTag.FoodTagRequest;
import com.shayanalejandra.nouri.dto.restaurantCategory.RestaurantCategoryRequest;
import com.shayanalejandra.nouri.entity.identity.User;
import com.shayanalejandra.nouri.entity.restaurant.CategoryRequest;
import com.shayanalejandra.nouri.entity.shared.RequestStatus;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.restaurant.CategoryRequestRepository;
import com.shayanalejandra.nouri.service.catalogue.FoodCategoryService;
import com.shayanalejandra.nouri.service.catalogue.FoodTagService;
import com.shayanalejandra.nouri.service.identity.UserService;

import lombok.RequiredArgsConstructor;

/**
 * Category requests (categoryRequests/{id}): restaurants can't create categories or tags themselves,
 * so they ask, and an admin approves (the category/tag is created) or rejects with a note.
 * One flow for the three kinds: RESTAURANT_CATEGORY, FOOD_CATEGORY and FOOD_TAG.
 * Lifecycle: PENDING -> APPROVED or REJECTED (RequestStatus).
 */
@Service
@RequiredArgsConstructor
public class CategoryRequestService {

    private final CategoryRequestRepository categoryRequestRepository;
    private final RestaurantCategoryService restaurantCategoryService;
    private final FoodCategoryService foodCategoryService;
    private final FoodTagService foodTagService;
    private final UserService userService;

    /** Restaurant: sends a PENDING request. 403 if the caller isn't a restaurant account. */
    public CategoryRequestResponse createRequest(String restaurantId, NewCategoryRequest request) {
        userService.requireProfile(restaurantId, User.UserRole.RESTAURANT);

        CategoryRequest categoryRequest = new CategoryRequest();
        categoryRequest.setRestaurantId(restaurantId);
        categoryRequest.setType(request.type());
        categoryRequest.setProposedName(request.proposedName().trim());
        categoryRequest.setReason(request.reason());
        //status stays PENDING (the entity's default)

        return CategoryRequestResponse.from(categoryRequestRepository.save(categoryRequest));
    }

    /** Restaurant: the requests it has sent, with the admins' answers. */
    public List<CategoryRequestResponse> getMyRequests(String restaurantId) {
        return categoryRequestRepository.findAllByRestaurantId(restaurantId).stream()
                .map(CategoryRequestResponse::from)
                .toList();
    }

    /** Admin: every request, in every status. */
    public List<CategoryRequestResponse> getAllRequests(String adminUid) {
        userService.requireRole(adminUid, User.UserRole.ADMIN);
        return categoryRequestRepository.findAll().stream()
                .map(CategoryRequestResponse::from)
                .toList();
    }

    /**
     * Admin: approves a PENDING request and creates the category/tag through its own service,
     * so the same rules apply (e.g. 409 if the name is already taken; the admin can send another finalName).
     * resultId links the request to what was created
     */
    public CategoryRequestResponse approveRequest(String adminUid, String requestId, CategoryApprovalRequest request) {
        CategoryRequest categoryRequest = findPendingRequest(adminUid, requestId);

        //finalName is optional: blank or missing = keep the restaurant's proposed name
        String finalName = (request.finalName() == null || request.finalName().isBlank())
                ? categoryRequest.getProposedName()
                : request.finalName().trim();

        //switch on the type: each kind is created by the service that owns it, which returns the new id
        String resultId = switch (categoryRequest.getType()) {
            case RESTAURANT_CATEGORY -> restaurantCategoryService
                    .createCategory(adminUid, new RestaurantCategoryRequest(finalName)).id();
            case FOOD_CATEGORY -> foodCategoryService
                    .createCategory(adminUid, new FoodCategoryRequest(finalName)).id();
            case FOOD_TAG -> foodTagService
                    .createTag(adminUid, new FoodTagRequest(finalName)).id();
        };

        categoryRequest.setStatus(RequestStatus.APPROVED);
        categoryRequest.setReviewedByUid(adminUid);
        categoryRequest.setFinalName(finalName);
        categoryRequest.setAdminNote(request.adminNote());
        categoryRequest.setResultId(resultId);
        return CategoryRequestResponse.from(categoryRequestRepository.save(categoryRequest));
    }

    /** Admin: rejects a PENDING request with a note for the restaurant. */
    public CategoryRequestResponse rejectRequest(String adminUid, String requestId, CategoryRejectionRequest request) {
        CategoryRequest categoryRequest = findPendingRequest(adminUid, requestId);

        categoryRequest.setStatus(RequestStatus.REJECTED);
        categoryRequest.setReviewedByUid(adminUid);
        categoryRequest.setAdminNote(request.adminNote());
        return CategoryRequestResponse.from(categoryRequestRepository.save(categoryRequest));
    }


    /** Help function: checks the admin role, then finds the request; 404 if missing, 409 if already reviewed */
    private CategoryRequest findPendingRequest(String adminUid, String requestId) {
        userService.requireRole(adminUid, User.UserRole.ADMIN);

        CategoryRequest categoryRequest = categoryRequestRepository.findById(requestId)
                .orElseThrow(() -> new NotFoundException("Category request not found"));

        if (categoryRequest.getStatus() != RequestStatus.PENDING) {
            throw new ConflictException("This request has already been reviewed");
        }
        return categoryRequest;
    }
}
