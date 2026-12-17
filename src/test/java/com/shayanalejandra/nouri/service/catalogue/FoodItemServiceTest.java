package com.shayanalejandra.nouri.service.catalogue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.shayanalejandra.nouri.dto.foodItem.FoodItemRequest;
import com.shayanalejandra.nouri.entity.catalogue.FoodCategory;
import com.shayanalejandra.nouri.entity.catalogue.FoodItem;
import com.shayanalejandra.nouri.entity.shared.Image;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.catalogue.FoodItemRepository;
import com.shayanalejandra.nouri.repository.catalogue.PostingRepository;
import com.shayanalejandra.nouri.service.storage.StorageService;

/** Unit tests for a food item's image: required on create, replaced on update, old file deleted unless still shown. */
@ExtendWith(MockitoExtension.class)
class FoodItemServiceTest {

    private static final String OWNER = "restaurant-1";
    private static final String ITEM = "item-1";
    private static final String IMAGE = "images/restaurant-1/new.png";
    private static final String OLD_IMAGE = "images/restaurant-1/old.png";

    @Mock
    private FoodItemRepository foodItemRepository;
    @Mock
    private PostingRepository postingRepository;
    @Mock
    private FoodCategoryService foodCategoryService;
    @Mock
    private FoodTagService foodTagService;
    @Mock
    private StorageService storageService;

    @InjectMocks
    private FoodItemService foodItemService;

    @BeforeEach
    void setUp() {
        //lenient: the tests that fail before the category check don't use it
        FoodCategory category = new FoodCategory();
        category.setId("cat-1");
        lenient().when(foodCategoryService.getActiveCategory("cat-1")).thenReturn(category);
        lenient().when(foodTagService.getActiveTags(any())).thenReturn(List.of());
        lenient().when(foodItemRepository.save(any(FoodItem.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void createFoodItem_savesTheCheckedImage() {
        Image image = new Image(IMAGE, "url");
        when(storageService.getOwnedImage(OWNER, IMAGE)).thenReturn(image);

        assertThat(foodItemService.createFoodItem(request(IMAGE), OWNER).image()).isEqualTo(image);
    }

    @Test
    void createFoodItem_imageNeverUploaded_isRefused_andNothingIsSaved() {
        when(storageService.getOwnedImage(OWNER, IMAGE)).thenThrow(new NotFoundException("Image not found"));

        assertThatThrownBy(() -> foodItemService.createFoodItem(request(IMAGE), OWNER))
                .isInstanceOf(NotFoundException.class);
        verify(foodItemRepository, never()).save(any(FoodItem.class));
    }

    @Test
    void updateFoodItem_newImage_deletesTheOldFileAfterSaving() {
        FoodItem item = item(OLD_IMAGE);
        when(foodItemRepository.findById(ITEM)).thenReturn(Optional.of(item));
        when(storageService.getOwnedImage(OWNER, IMAGE)).thenReturn(new Image(IMAGE, "url"));

        foodItemService.updateFoodItem(ITEM, request(IMAGE), OWNER);

        assertThat(item.getImage().getStoragePath()).isEqualTo(IMAGE);
        InOrder order = inOrder(foodItemRepository, storageService);
        order.verify(foodItemRepository).save(item);
        order.verify(storageService).deleteImage(OWNER, OLD_IMAGE);
    }

    @Test
    void updateFoodItem_oldImageStillOnAPosting_isKept() {
        //Postings keep the image they were published with, for history
        when(foodItemRepository.findById(ITEM)).thenReturn(Optional.of(item(OLD_IMAGE)));
        when(storageService.getOwnedImage(OWNER, IMAGE)).thenReturn(new Image(IMAGE, "url"));
        when(postingRepository.existsByImagePath(OLD_IMAGE)).thenReturn(true);

        foodItemService.updateFoodItem(ITEM, request(IMAGE), OWNER);

        verify(storageService, never()).deleteImage(anyString(), anyString());
    }

    @Test
    void updateFoodItem_sameImage_isNotCheckedOrDeleted() {
        when(foodItemRepository.findById(ITEM)).thenReturn(Optional.of(item(IMAGE)));

        foodItemService.updateFoodItem(ITEM, request(IMAGE), OWNER);

        verify(storageService, never()).getOwnedImage(anyString(), anyString());
        verify(storageService, never()).deleteImage(anyString(), anyString());
    }

    @Test
    void updateFoodItem_olderItemWithoutImage_getsOne() {
        //Items created before images were required have none; an update must add one
        when(foodItemRepository.findById(ITEM)).thenReturn(Optional.of(item(null)));
        when(storageService.getOwnedImage(OWNER, IMAGE)).thenReturn(new Image(IMAGE, "url"));

        assertThat(foodItemService.updateFoodItem(ITEM, request(IMAGE), OWNER).image().getStoragePath())
                .isEqualTo(IMAGE);
        verify(storageService, never()).deleteImage(anyString(), anyString());
    }

    @Test
    void deleteFoodItem_alsoDeletesItsImage() {
        when(foodItemRepository.findById(ITEM)).thenReturn(Optional.of(item(OLD_IMAGE)));

        foodItemService.deleteFoodItem(ITEM, OWNER);

        verify(foodItemRepository).deleteById(ITEM);
        verify(storageService).deleteImage(OWNER, OLD_IMAGE);
    }

    /** Help function: a request with this image path, everything else valid */
    private static FoodItemRequest request(String imagePath) {
        return new FoodItemRequest("Soup", null, 500L, "cat-1", null, imagePath, null, null);
    }

    /** Help function: the owner's item, with this image (null = an item from before images were required) */
    private static FoodItem item(String imagePath) {
        FoodItem item = new FoodItem();
        item.setId(ITEM);
        item.setRestaurantId(OWNER);
        item.setCategoryId("cat-1");
        item.setImage(imagePath == null ? null : new Image(imagePath, "url"));
        return item;
    }
}
