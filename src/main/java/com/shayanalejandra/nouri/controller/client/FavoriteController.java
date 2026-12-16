package com.shayanalejandra.nouri.controller.client;

import java.net.URI;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.shayanalejandra.nouri.dto.favorite.FavoriteResponse;
import com.shayanalejandra.nouri.service.client.FavoriteService;

import lombok.RequiredArgsConstructor;

/**
 * The signed-in client's favorite branches. The client id is the caller's uid from the verified token.
 * Client-only: every endpoint answers 403 for restaurants, admins and clients without a profile.
 * No request body anywhere: the branch id is in the URL.
 * See FoodItemController for what each Spring annotation does.
 */
@RestController
@RequestMapping("/api/favorites")
@RequiredArgsConstructor
public class FavoriteController {

    private final FavoriteService favoriteService;

    /** 200 with the caller's favorites (empty list if none). */
    @GetMapping
    public List<FavoriteResponse> getMyFavorites(@AuthenticationPrincipal Jwt token) {
        return favoriteService.getFavorites(token.getSubject());
    }

    /** 201 Created. 404 if the branch doesn't exist, 409 if it's already a favorite. */
    @PostMapping("/{branchId}")
    public ResponseEntity<FavoriteResponse> addFavorite(@AuthenticationPrincipal Jwt token,
                                                        @PathVariable String branchId) {
        FavoriteResponse created = favoriteService.addFavorite(token.getSubject(), branchId);
        return ResponseEntity.created(URI.create("/api/favorites/" + branchId)).body(created);
    }

    /** 204 No Content. 404 if it wasn't a favorite. */
    @DeleteMapping("/{branchId}")
    public ResponseEntity<Void> removeFavorite(@AuthenticationPrincipal Jwt token, @PathVariable String branchId) {
        favoriteService.removeFavorite(token.getSubject(), branchId);
        return ResponseEntity.noContent().build();
    }
}
