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

import com.shayanalejandra.nouri.dto.foodTag.FoodTagRequest;
import com.shayanalejandra.nouri.dto.foodTag.FoodTagResponse;
import com.shayanalejandra.nouri.security.AdminOnly;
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
    @AdminOnly
    @GetMapping("/all")
    public List<FoodTagResponse> getAllTags() {
        return foodTagService.getAllTags();
    }

    /** Admin: 201 Created, 409 if the name is taken (ignoring case). */
    @AdminOnly
    @PostMapping
    public ResponseEntity<FoodTagResponse> createTag(@Valid @RequestBody FoodTagRequest request) {
        FoodTagResponse created = foodTagService.createTag(request);
        return ResponseEntity.created(URI.create("/api/food-tags/" + created.id())).body(created);
    }

    /** Admin: rename. 409 if another tag already has the name. */
    @AdminOnly
    @PutMapping("/{id}")
    public FoodTagResponse renameTag(@PathVariable String id,
                                     @Valid @RequestBody FoodTagRequest request) {
        return foodTagService.renameTag(id, request);
    }

    /** Admin: hide it from restaurants. 409 while a non-archived food item uses it. */
    @AdminOnly
    @PatchMapping("/{id}/deactivate")
    public FoodTagResponse deactivateTag(@PathVariable String id) {
        return foodTagService.setTagActive(id, false);
    }

    /** Admin: make it available again. */
    @AdminOnly
    @PatchMapping("/{id}/activate")
    public FoodTagResponse activateTag(@PathVariable String id) {
        return foodTagService.setTagActive(id, true);
    }
}
