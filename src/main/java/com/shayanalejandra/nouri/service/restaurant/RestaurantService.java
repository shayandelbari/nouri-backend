package com.shayanalejandra.nouri.service.restaurant;

import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;

import com.shayanalejandra.nouri.dto.restaurant.RestaurantRequest;
import com.shayanalejandra.nouri.dto.restaurant.RestaurantResponse;
import com.shayanalejandra.nouri.dto.restaurant.RestaurantStatusRequest;
import com.shayanalejandra.nouri.entity.identity.User;
import com.shayanalejandra.nouri.entity.restaurant.Branch;
import com.shayanalejandra.nouri.entity.restaurant.Restaurant;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.DocumentAlreadyExistsException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.restaurant.BranchRepository;
import com.shayanalejandra.nouri.repository.restaurant.RestaurantRepository;
import com.shayanalejandra.nouri.service.identity.UserService;

import lombok.RequiredArgsConstructor;

/**
 * Restaurant profiles (restaurants/{uid}). The document id is the owner's uid, the same id as users/{uid}
 * (same idea as ClientService), and the uid always comes from the verified token.
 * Lifecycle, decided by admins: PENDING -> APPROVED or REJECTED; APPROVED -> SUSPENDED -> APPROVED again.
 * Only APPROVED restaurants are shown to clients and can publish postings (PostingService.publishPosting).
 */
@Service
@RequiredArgsConstructor
public class RestaurantService {

    private final RestaurantRepository restaurantRepository;
    private final BranchRepository branchRepository;
    private final RestaurantCategoryService restaurantCategoryService;
    private final UserService userService;

    /**
     * Creates the caller's restaurant, once, after POST /api/me with role RESTAURANT. It starts PENDING.
     * Fails if the caller isn't a restaurant account (403), the category isn't active (404/409)
     * or the profile already exists (409)
     */
    public RestaurantResponse createRestaurantProfile(String uid, RestaurantRequest request) {
        userService.requireRole(uid, User.UserRole.RESTAURANT);
        restaurantCategoryService.getActiveCategory(request.categoryId());

        Restaurant restaurant = new Restaurant();
        restaurant.setName(request.name().trim());
        restaurant.setPhone(request.phone());
        restaurant.setImage(request.image());
        restaurant.setCategoryId(request.categoryId());
        //status stays PENDING (the entity's default) until an admin approves it

        //create(id, ...) refuses to overwrite -> DocumentAlreadyExistsException -> 409 (same as ClientService)
        try {
            return RestaurantResponse.from(restaurantRepository.create(uid, restaurant));
        } catch (DocumentAlreadyExistsException e) {
            throw new ConflictException("A restaurant profile already exists for this user");
        }
    }

    /** The caller's restaurant, in any status. 404 if they never created one. */
    public RestaurantResponse getMyRestaurant(String uid) {
        return RestaurantResponse.from(findRestaurant(uid));
    }

    /**
     * Replaces the editable fields of the caller's restaurant.
     * A REJECTED restaurant goes back to PENDING, so fixing the profile sends it to the admins again.
     * A new name is also copied into the restaurant's branches (Branch.restaurantName)
     */
    public RestaurantResponse updateMyRestaurant(String uid, RestaurantRequest request) {
        Restaurant restaurant = findRestaurant(uid);
        restaurantCategoryService.getActiveCategory(request.categoryId());

        String newName = request.name().trim();
        boolean renamed = !Objects.equals(restaurant.getName(), newName);

        restaurant.setName(newName);
        restaurant.setPhone(request.phone());
        restaurant.setImage(request.image());
        restaurant.setCategoryId(request.categoryId());

        if (restaurant.getStatus() == Restaurant.RestaurantStatus.REJECTED) {
            restaurant.setStatus(Restaurant.RestaurantStatus.PENDING);
            restaurant.setStatusReason(null);
        }

        Restaurant saved = restaurantRepository.save(restaurant);

        //Branches keep a copy of the name (Firestore has no joins), so it's refreshed here.
        //Postings and orders keep the name they had when they were published/placed
        if (renamed) {
            for (Branch branch : branchRepository.findAllByRestaurantId(uid)) {
                branch.setRestaurantName(newName);
                branchRepository.save(branch);
            }
        }
        return RestaurantResponse.from(saved);
    }

    /** What clients see: APPROVED restaurants only. */
    public List<RestaurantResponse> getApprovedRestaurants() {
        return restaurantRepository.findAllByStatus(Restaurant.RestaurantStatus.APPROVED).stream()
                .map(RestaurantResponse::from)
                .toList();
    }

    /** One restaurant for clients. 404 unless it's APPROVED, so pending or suspended ones stay hidden. */
    public RestaurantResponse getApprovedRestaurant(String restaurantId) {
        return RestaurantResponse.from(getApprovedRestaurantEntity(restaurantId));
    }

    /** Admin: every restaurant, in every status (e.g. to find the PENDING ones). */
    public List<RestaurantResponse> getAllRestaurants(String adminUid) {
        userService.requireRole(adminUid, User.UserRole.ADMIN);
        return restaurantRepository.findAll().stream()
                .map(RestaurantResponse::from)
                .toList();
    }

    /** Admin: PENDING or SUSPENDED -> APPROVED. 409 from any other status. */
    public RestaurantResponse approveRestaurant(String adminUid, String restaurantId) {
        userService.requireRole(adminUid, User.UserRole.ADMIN);
        Restaurant restaurant = findRestaurant(restaurantId);

        if (restaurant.getStatus() != Restaurant.RestaurantStatus.PENDING
                && restaurant.getStatus() != Restaurant.RestaurantStatus.SUSPENDED) {
            throw new ConflictException("Only pending or suspended restaurants can be approved");
        }
        restaurant.setStatus(Restaurant.RestaurantStatus.APPROVED);
        restaurant.setStatusReason(null);
        return RestaurantResponse.from(restaurantRepository.save(restaurant));
    }

    /** Admin: PENDING -> REJECTED, with the reason. 409 from any other status. */
    public RestaurantResponse rejectRestaurant(String adminUid, String restaurantId, RestaurantStatusRequest request) {
        userService.requireRole(adminUid, User.UserRole.ADMIN);
        Restaurant restaurant = findRestaurant(restaurantId);

        if (restaurant.getStatus() != Restaurant.RestaurantStatus.PENDING) {
            throw new ConflictException("Only pending restaurants can be rejected");
        }
        restaurant.setStatus(Restaurant.RestaurantStatus.REJECTED);
        restaurant.setStatusReason(request.reason());
        return RestaurantResponse.from(restaurantRepository.save(restaurant));
    }

    /** Admin: APPROVED -> SUSPENDED, with the reason. 409 from any other status. */
    public RestaurantResponse suspendRestaurant(String adminUid, String restaurantId, RestaurantStatusRequest request) {
        userService.requireRole(adminUid, User.UserRole.ADMIN);
        Restaurant restaurant = findRestaurant(restaurantId);

        if (restaurant.getStatus() != Restaurant.RestaurantStatus.APPROVED) {
            throw new ConflictException("Only approved restaurants can be suspended");
        }
        restaurant.setStatus(Restaurant.RestaurantStatus.SUSPENDED);
        restaurant.setStatusReason(request.reason());
        return RestaurantResponse.from(restaurantRepository.save(restaurant));
    }

    /** Used by BranchService: the caller's restaurant or 404 (also covers "not a restaurant account"). */
    public Restaurant getMyRestaurantEntity(String uid) {
        return findRestaurant(uid);
    }

    /** Used by BranchService: an APPROVED restaurant or 404. */
    public Restaurant getApprovedRestaurantEntity(String restaurantId) {
        return restaurantRepository.findById(restaurantId)
                .filter(restaurant -> restaurant.getStatus() == Restaurant.RestaurantStatus.APPROVED)
                .orElseThrow(() -> new NotFoundException("Restaurant not found"));
    }


    /** Help function: findById returns an Optional; orElseThrow gives the restaurant or throws 404 */
    private Restaurant findRestaurant(String restaurantId) {
        return restaurantRepository.findById(restaurantId)
                .orElseThrow(() -> new NotFoundException("Restaurant not found"));
    }
}
