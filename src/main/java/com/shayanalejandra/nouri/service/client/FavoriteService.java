package com.shayanalejandra.nouri.service.client;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.shayanalejandra.nouri.dto.favorite.FavoriteResponse;
import com.shayanalejandra.nouri.entity.client.Favorite;
import com.shayanalejandra.nouri.entity.identity.User;
import com.shayanalejandra.nouri.entity.restaurant.Branch;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.DocumentAlreadyExistsException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.client.FavoriteRepository;
import com.shayanalejandra.nouri.repository.restaurant.BranchRepository;
import com.shayanalejandra.nouri.service.identity.UserService;

import lombok.RequiredArgsConstructor;

/**
 * A client's favorite branches (favorites/{clientId}_{branchId}).
 * clientId is always the caller's uid from the verified token, so a client only sees and changes its own favorites.
 * Favorites are client-only: every method starts with userService.requireProfile(clientId, CLIENT).
 * The fixed document id (FavoriteRepository.idFor) means each branch can be a favorite only once per client.
 */
@Service
@RequiredArgsConstructor
public class FavoriteService {

    private final FavoriteRepository favoriteRepository;
    private final BranchRepository branchRepository;
    private final UserService userService;

    /**
     * Adds a branch to the caller's favorites.
     * Fails if the caller isn't a client with a profile (403), the branch doesn't exist (404) or it's already a favorite (409)
     */
    public FavoriteResponse addFavorite(String clientId, String branchId) {
        userService.requireProfile(clientId, User.UserRole.CLIENT);

        Branch branch = branchRepository.findById(branchId)
                .orElseThrow(() -> new NotFoundException("Branch not found"));

        //@AllArgsConstructor order: (clientId, branchId, restaurantId). restaurantId is copied from the branch
        Favorite favorite = new Favorite(clientId, branchId, branch.getRestaurantId());

        //create() refuses to overwrite an existing document -> DocumentAlreadyExistsException -> 409
        try {
            Favorite saved = favoriteRepository.create(FavoriteRepository.idFor(clientId, branchId), favorite);
            return FavoriteResponse.from(saved, branch);
        } catch (DocumentAlreadyExistsException e) {
            throw new ConflictException("This branch is already in your favorites");
        }
    }

    /** Removes a branch from the caller's favorites. 403 if the caller isn't a client with a profile, 404 if it wasn't a favorite. */
    public void removeFavorite(String clientId, String branchId) {
        userService.requireProfile(clientId, User.UserRole.CLIENT);

        String favoriteId = FavoriteRepository.idFor(clientId, branchId);

        //The id contains the caller's uid, so a client can only ever reach its own favorites
        if (!favoriteRepository.existsById(favoriteId)) {
            throw new NotFoundException("This branch isn't in your favorites");
        }
        favoriteRepository.deleteById(favoriteId);
    }

    /**
     * The caller's favorites with each branch's name and restaurant name
     * Loads every branch in one batch call (findAllByIds -> Firestore getAll) instead of one call per favorite
     * 403 if the caller isn't a client with a profile (a restaurant would otherwise just get an empty list)
     */
    public List<FavoriteResponse> getFavorites(String clientId) {
        userService.requireProfile(clientId, User.UserRole.CLIENT);

        List<Favorite> favorites = favoriteRepository.findAllByClientId(clientId);

        //map(Favorite::getBranchId) collects the branch ids; the result is a Map: branchId -> Branch
        Map<String, Branch> branches = branchRepository.findAllByIds(
                favorites.stream().map(Favorite::getBranchId).toList());

        return favorites.stream()
                .map(favorite -> FavoriteResponse.from(favorite, branches.get(favorite.getBranchId())))
                .toList();
    }
}
