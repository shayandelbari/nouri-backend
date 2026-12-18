package com.shayanalejandra.nouri.service.catalogue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.google.cloud.Timestamp;
import com.shayanalejandra.nouri.dto.posting.PostingRequest;
import com.shayanalejandra.nouri.entity.catalogue.Posting;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.repository.catalogue.PostingRepository;
import com.shayanalejandra.nouri.repository.restaurant.RestaurantRepository;
import com.shayanalejandra.nouri.service.client.FavoriteNotifications;
import com.shayanalejandra.nouri.service.restaurant.BranchService;

/** Unit tests for expiring postings, and for keeping a posting at its branch. */
@ExtendWith(MockitoExtension.class)
class PostingServiceTest {

    private static final String OWNER = "restaurant-1";

    @Mock
    private PostingRepository postingRepository;
    @Mock
    private RestaurantRepository restaurantRepository;
    @Mock
    private FoodItemService foodItemService;
    @Mock
    private BranchService branchService;
    @Mock
    private FavoriteNotifications favoriteNotifications;

    @InjectMocks
    private PostingService postingService;

    @Test
    void expirePostings_marksOnlyTheOnesPastTheirDate() {
        when(postingRepository.findAllByStatus(Posting.PostingStatus.ACTIVE))
                .thenReturn(List.of(posting("old", -60), posting("current", 60)));

        assertThat(postingService.expirePostings()).isEqualTo(1);
        verify(postingRepository).expireAllByIds(List.of("old"));
    }

    @Test
    void expirePostings_nothingPastItsDate_writesNothing() {
        when(postingRepository.findAllByStatus(Posting.PostingStatus.ACTIVE)).thenReturn(List.of(posting("current", 60)));

        assertThat(postingService.expirePostings()).isZero();
        verify(postingRepository, never()).expireAllByIds(any());
    }

    @Test
    void updatePosting_anotherBranch_isRefused() {
        when(postingRepository.findById("draft")).thenReturn(Optional.of(posting("draft", 60)));
        PostingRequest request = new PostingRequest("food-1", "branch-2", 500L, 3, null, Instant.now().plusSeconds(60));

        assertThatThrownBy(() -> postingService.updatePosting("draft", request, OWNER))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("another branch");
        verify(postingRepository, never()).save(any(Posting.class));
    }

    /** Help function: a draft at branch-1 that expires this many seconds from now (negative = already did) */
    private static Posting posting(String id, long expiresInSeconds) {
        Posting posting = new Posting();
        posting.setId(id);
        posting.setRestaurantId(OWNER);
        posting.setBranchId("branch-1");
        posting.setExpiryDate(Timestamp.ofTimeSecondsAndNanos(Instant.now().getEpochSecond() + expiresInSeconds, 0));
        return posting;
    }
}
