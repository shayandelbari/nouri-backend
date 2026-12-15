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

import com.shayanalejandra.nouri.dto.foodTag.FoodTagRequest;
import com.shayanalejandra.nouri.dto.foodTag.FoodTagResponse;
import com.shayanalejandra.nouri.service.catalogue.FoodTagService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Food tags. Anyone signed in can list the active ones; the rest is admin-only (403 otherwise).
 * No DELETE: food items keep pointing at their tag, so it's deactivated instead.
 * See FoodItemController for what each Spring annotation does.
 */
@RestController
@RequestMapping("/api/food-tags")
@RequiredArgsConstructor
public class FoodTagController {

    private final FoodTagService foodTagService;

    /** Active tags only: what restaurants pick from when creating a food item. */
    @GetMapping
    public List<FoodTagResponse> getAvailableTags() {
        return foodTagService.getAvailableTags();
    }

    /** Admin: all tags, deactivated ones included. */
    @GetMapping("/all")
    public List<FoodTagResponse> getAllTags(@AuthenticationPrincipal Jwt token) {
        return foodTagService.getAllTags(token.getSubject());
    }

    /** Admin: 201 Created, 409 if the name is taken (ignoring case). */
    @PostMapping
    public ResponseEntity<FoodTagResponse> createTag(@AuthenticationPrincipal Jwt token,
                                                     @Valid @RequestBody FoodTagRequest request) {
        FoodTagResponse created = foodTagService.createTag(token.getSubject(), request);
        return ResponseEntity.created(URI.create("/api/food-tags/" + created.id())).body(created);
    }

    /** Admin: rename. 409 if another tag already has the name. */
    @PutMapping("/{id}")
    public FoodTagResponse renameTag(@AuthenticationPrincipal Jwt token, @PathVariable String id,
                                     @Valid @RequestBody FoodTagRequest request) {
        return foodTagService.renameTag(token.getSubject(), id, request);
    }

    /** Admin: hide it from restaurants. 409 while a non-archived food item uses it. */
    @PatchMapping("/{id}/deactivate")
    public FoodTagResponse deactivateTag(@AuthenticationPrincipal Jwt token, @PathVariable String id) {
        return foodTagService.setTagActive(token.getSubject(), id, false);
    }

    /** Admin: make it available again. */
    @PatchMapping("/{id}/activate")
    public FoodTagResponse activateTag(@AuthenticationPrincipal Jwt token, @PathVariable String id) {
        return foodTagService.setTagActive(token.getSubject(), id, true);
    }
}
