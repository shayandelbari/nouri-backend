package com.shayanalejandra.nouri.service.catalogue;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.shayanalejandra.nouri.dto.foodTag.FoodTagRequest;
import com.shayanalejandra.nouri.dto.foodTag.FoodTagResponse;
import com.shayanalejandra.nouri.entity.catalogue.FoodTag;
import com.shayanalejandra.nouri.entity.identity.User;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.catalogue.FoodTagRepository;
import com.shayanalejandra.nouri.repository.catalogue.FoodItemRepository;
import com.shayanalejandra.nouri.service.identity.UserService;

import lombok.RequiredArgsConstructor;

/**
 * Food tags (foodTags/{id}). Only admins add, rename and (de)activate them.
 * A food item can have none or many, and they must be active when the item is created or edited.
 *
 * Admin methods start with userService.requireRole(adminUid, ADMIN): 403 for any other role.
 * FoodTags are never deleted: food items keep pointing at them, so they're deactivated instead.
 */
@Service
@RequiredArgsConstructor
public class FoodTagService {

    private final FoodTagRepository foodTagRepository;
    private final FoodItemRepository foodItemRepository;
    private final UserService userService;

    /** The tags a restaurant can pick from. */
    public List<FoodTagResponse> getAvailableTags() {
        //findAll() reads the whole (small, admin-managed) collection; filter keeps only active ones
        return foodTagRepository.findAll().stream()
                .filter(FoodTag::isActive)
                .map(FoodTagResponse::from)
                .toList();
    }

    /** Admin: all tags, deactivated ones included. */
    public List<FoodTagResponse> getAllTags(String adminUid) {
        userService.requireRole(adminUid, User.UserRole.ADMIN);
        return foodTagRepository.findAll().stream()
                .map(FoodTagResponse::from)
                .toList();
    }

    /** Create a foodTag and check names. */
    public FoodTagResponse createTag(String adminUid, FoodTagRequest request) {
        userService.requireRole(adminUid, User.UserRole.ADMIN);

        checkNameIsFree(request.name(), null);

        FoodTag tag = new FoodTag();
        tag.setName(request.name().trim());
        tag.setActive(true);

        //save(): no id yet, so Firestore generates one
        return FoodTagResponse.from(foodTagRepository.save(tag));
    }

    /** Update a foodTag and check names. */
    public FoodTagResponse renameTag(String adminUid, String tagId, FoodTagRequest request) {
        userService.requireRole(adminUid, User.UserRole.ADMIN);

        FoodTag tag = foodTagRepository.findById(tagId)
                .orElseThrow(() -> new NotFoundException("Food tag not found"));

        checkNameIsFree(request.name(), tagId);
        tag.setName(request.name().trim());

        return FoodTagResponse.from(foodTagRepository.save(tag));
    }

    /** Admin: deactivate (false) or reactivate (true). 409 when deactivating a tag a food item still uses. */
    public FoodTagResponse setTagActive(String adminUid, String tagId, boolean active) {
        userService.requireRole(adminUid, User.UserRole.ADMIN);

        FoodTag tag = foodTagRepository.findById(tagId)
                .orElseThrow(() -> new NotFoundException("Food tag not found"));

        //Only deactivating is restricted; reactivating is always allowed.
        //Archived items don't count: they can't be edited or posted until they're unarchived
        if (!active && foodItemRepository.existsActiveByTagId(tagId)) {
            throw new ConflictException("This tag is used by a food item and can't be deactivated");
        }
        tag.setActive(active);

        return FoodTagResponse.from(foodTagRepository.save(tag));
    }

    /**
     * Used by FoodItemService. Tags are optional: null/empty gives an empty list.
     * Returns the tags without duplicates. 404 if one doesn't exist, 409 if an admin deactivated it.
     * Just helps check if what the user sent as tags are actually all valid tags
     */
    public List<FoodTag> getActiveTags(List<String> tagIds) {
        if (tagIds == null || tagIds.isEmpty()) {
            return new ArrayList<>();
        }

        //distinct(): drops repeated ids, so ["a","a"] counts once
        List<String> uniqueIds = tagIds.stream().distinct().toList();
        Map<String, FoodTag> tags = foodTagRepository.findAllByIds(uniqueIds);

        //Goes through the ids in the order sent: missing -> 404, deactivated -> 409, otherwise keep the tag
        return uniqueIds.stream()
                .map(tagId -> {
                    FoodTag tag = tags.get(tagId);
                    if (tag == null) {
                        throw new NotFoundException("Food tag not found: " + tagId);
                    }
                    if (!tag.isActive()) {
                        throw new ConflictException("Food tag is no longer available: " + tag.getName());
                    }
                    return tag;
                })
                .toList();
    }

    /**
     * Loads many tags in one call (to build lists of food items).
     * findAllByIds uses Firestore's getAll(): one round-trip for every id. Ids with no document are left out of the Map.
     */
    public Map<String, FoodTag> getTagsByIds(Collection<String> tagIds) {
        return foodTagRepository.findAllByIds(tagIds);
    }

    /** Help function: 409 if another tag already has this name (ignoring case and spaces around it) */
    private void checkNameIsFree(String name, String tagId) {
        //anyMatch: true as soon as one element passes the test (stops there).
        //The id check skips the tag being renamed, so changing only its case (pasta -> Pasta) is allowed
        boolean taken = foodTagRepository.findAll().stream()
                .anyMatch(other -> !other.getId().equals(tagId)
                        && other.getName().equalsIgnoreCase(name.trim()));

        if (taken) {
            throw new ConflictException("A food tag named \"" + name.trim() + "\" already exists");
        }
    }
}
