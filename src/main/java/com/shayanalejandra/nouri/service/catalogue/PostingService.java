package com.shayanalejandra.nouri.service.catalogue;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;

import com.google.cloud.Timestamp;
import com.shayanalejandra.nouri.dto.posting.PostingRequest;
import com.shayanalejandra.nouri.dto.posting.PostingResponse;
import com.shayanalejandra.nouri.entity.catalogue.FoodItem;
import com.shayanalejandra.nouri.entity.catalogue.Posting;
import com.shayanalejandra.nouri.entity.restaurant.Branch;
import com.shayanalejandra.nouri.entity.restaurant.Restaurant;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.ForbiddenException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.security.Ownership;
import com.shayanalejandra.nouri.service.client.FavoriteNotifications;
import com.shayanalejandra.nouri.service.restaurant.BranchService;
import com.shayanalejandra.nouri.repository.catalogue.PostingRepository;
import com.shayanalejandra.nouri.repository.restaurant.RestaurantRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Postings (postings/{id}): a food item offered at a discount at one branch, until expiryDate.
 * Lifecycle: DRAFT (editable) -> publish -> ACTIVE -> SOLD_OUT / EXPIRED, or CANCELLED by the restaurant.
 * restaurantId is always the caller's uid, taken from the verified token.
 * Branch ownership comes from BranchService.getOwnedBranch; restaurants are only read here,
 * so their repository is used directly (RestaurantService holds the rules for changing them).
 * Dates: DTOs use java.time.Instant, entities use Firestore's com.google.cloud.Timestamp (see toTimestamp).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PostingService {

    private final PostingRepository postingRepository;
    private final RestaurantRepository restaurantRepository;
    private final FoodItemService foodItemService;
    private final BranchService branchService;
    private final FavoriteNotifications favoriteNotifications;

    /**
     * Creates a DRAFT posting. Clients don't see it until it's published.
     * Fails if the food item or branch isn't the restaurant's (403/404), the item is archived (409)
     * or the price isn't lower than the item's regular price (409)
     */
    public PostingResponse createPosting(PostingRequest request, String restaurantId) {

        //The food item must be this restaurant's and not archived; the branch must be this restaurant's
        FoodItem foodItem = foodItemService.getPostableFoodItem(request.foodItemId(), restaurantId);
        Branch branch = branchService.getOwnedBranch(request.branchId(), restaurantId);

        //A posting is a discount, so it must cost less than the item normally does
        if (request.price() >= foodItem.getRegularPrice()) {
            throw new ConflictException("The posting price must be lower than the regular price");
        }

        Posting posting = new Posting();
        posting.setRestaurantId(restaurantId);
        posting.setFoodItemId(foodItem.getId());
        posting.setBranchId(branch.getId());
        posting.setOriginalPrice(foodItem.getRegularPrice()); //copied, never sent by the client
        posting.setPrice(request.price());
        posting.setInventory(request.inventory());
        posting.setMaxPerOrder(request.maxPerOrder()); //null = no limit
        posting.setExpiryDate(toTimestamp(request.expiryDate()));
        posting.setStatus(Posting.PostingStatus.DRAFT);

        return PostingResponse.from(postingRepository.save(posting));
    }

    /**
     * Edits a posting. Only DRAFT postings can be edited (409 otherwise):
     * once published, clients may already have it in their cart. Its branch can never change (409).
     */
    public PostingResponse updatePosting(String postingId, PostingRequest request, String restaurantId) {

        Posting posting = findOwnedPosting(postingId, restaurantId);

        if (posting.getStatus() != Posting.PostingStatus.DRAFT) {
            throw new ConflictException("Only draft postings can be edited");
        }

        //A posting stays at the branch it was made for: the food is physically there
        if (!posting.getBranchId().equals(request.branchId())) {
            throw new ConflictException("A posting can't be moved to another branch");
        }

        //Same check as create, since the draft may switch to another item
        FoodItem foodItem = foodItemService.getPostableFoodItem(request.foodItemId(), restaurantId);

        if (request.price() >= foodItem.getRegularPrice()) {
            throw new ConflictException("The posting price must be lower than the regular price");
        }

        posting.setFoodItemId(foodItem.getId());
        posting.setOriginalPrice(foodItem.getRegularPrice());
        posting.setPrice(request.price());
        posting.setInventory(request.inventory());
        posting.setMaxPerOrder(request.maxPerOrder());
        posting.setExpiryDate(toTimestamp(request.expiryDate()));

        return PostingResponse.from(postingRepository.save(posting));
    }

    /**
     * Publishes a DRAFT posting: copies the food item, branch and restaurant data into it
     * (Firestore has no joins, so clients search and filter on these copies) and makes it ACTIVE.
     * Fails if the restaurant isn't approved (403), or the posting isn't a draft, its item was archived,
     * its branch isn't OPEN or its expiry date has passed (409)
     */
    public PostingResponse publishPosting(String postingId, String restaurantId) {

        Posting posting = findOwnedPosting(postingId, restaurantId);

        if (posting.getStatus() != Posting.PostingStatus.DRAFT) {
            throw new ConflictException("Only draft postings can be published");
        }

        Restaurant restaurant = restaurantRepository.findById(restaurantId)
                .orElseThrow(() -> new NotFoundException("Restaurant not found"));

        if (restaurant.getStatus() != Restaurant.RestaurantStatus.APPROVED) {
            throw new ForbiddenException("The restaurant must be approved before publishing postings");
        }

        //Timestamp.compareTo: negative/0 = expiryDate is now or earlier, so the pickup window already ended
        if (posting.getExpiryDate().compareTo(Timestamp.now()) <= 0) {
            throw new ConflictException("This posting's expiry date has already passed");
        }

        //Checked again: the item may have been archived since the draft was saved
        FoodItem foodItem = foodItemService.getPostableFoodItem(posting.getFoodItemId(), restaurantId);
        Branch branch = branchService.getOwnedBranch(posting.getBranchId(), restaurantId);

        //Clients can't pick up food at a paused or closed branch
        if (branch.getStatus() != Branch.BranchStatus.OPEN) {
            throw new ConflictException("The branch must be open to publish postings");
        }

        //-- copied at publish --
        posting.setFoodName(foodItem.getName());
        posting.setFoodDescription(foodItem.getDescription());
        posting.setRestaurantName(restaurant.getName());
        posting.setBranchName(branch.getName());
        posting.setCategoryId(foodItem.getCategoryId());
        posting.setTagIds(foodItem.getTagIds());
        posting.setAllergens(foodItem.getAllergens());
        posting.setMayContain(foodItem.getMayContain());
        posting.setImage(foodItem.getImage());
        posting.setLocation(branch.getLocation());

        posting.setStatus(Posting.PostingStatus.ACTIVE);
        posting.setPublishedAt(Timestamp.now()); //Timestamp.now(): the current time
        Posting published = postingRepository.save(posting);

        log.info("Posting {} published by restaurant {} at branch {} ({} in stock)", postingId, restaurantId,
                posting.getBranchId(), posting.getInventory());
        favoriteNotifications.notifyFollowers(published); //in the background
        return PostingResponse.from(published);
    }

    /** Cancels a DRAFT or ACTIVE posting. 409 if it already sold out, expired or was cancelled. */
    public PostingResponse cancelPosting(String postingId, String restaurantId) {

        Posting posting = findOwnedPosting(postingId, restaurantId);

        if (posting.getStatus() != Posting.PostingStatus.DRAFT
                && posting.getStatus() != Posting.PostingStatus.ACTIVE) {
            throw new ConflictException("This posting can no longer be cancelled");
        }

        Posting.PostingStatus previous = posting.getStatus();
        posting.setStatus(Posting.PostingStatus.CANCELLED);
        PostingResponse response = PostingResponse.from(postingRepository.save(posting));
        log.info("Posting {} cancelled by restaurant {} (was {})", postingId, restaurantId, previous);
        return response;
    }

    /**
     * ACTIVE postings past their expiry date -> EXPIRED. Called by PostingScheduler. Returns how many.
     * Without this they'd stay ACTIVE forever, and BranchService would refuse to pause or close their branch.
     * SOLD_OUT ones stay SOLD_OUT (they block nothing), and drafts stay drafts, so they can be given a new date.
     */
    public int expirePostings() {
        Timestamp now = Timestamp.now();

        List<String> expired = postingRepository.findAllByStatus(Posting.PostingStatus.ACTIVE).stream()
                .filter(posting -> posting.getExpiryDate().compareTo(now) <= 0) //now or earlier
                .map(Posting::getId)
                .toList();

        if (!expired.isEmpty()) {
            postingRepository.expireAllByIds(expired);
        }
        return expired.size();
    }

    /** All of the restaurant's postings, in every status. */
    public List<PostingResponse> getPostingsByResId(String restaurantId) {
        return postingRepository.findAllByRestaurantId(restaurantId).stream()
                .map(PostingResponse::from)
                .toList();
    }

    /**
     * What clients see for a branch: ACTIVE postings whose expiry date hasn't passed
     * (checked here too, because PostingScheduler only marks them EXPIRED every few minutes)
     */
    public List<PostingResponse> getActivePostingsByBranchId(String branchId) {
        Timestamp now = Timestamp.now();

        return postingRepository.findAllByBranchIdAndStatus(branchId, Posting.PostingStatus.ACTIVE).stream()
                .filter(posting -> posting.getExpiryDate().compareTo(now) > 0) //expiry still in the future
                .map(PostingResponse::from)
                .toList();
    }

    /**
     * What clients browse on their home screen: every ACTIVE posting, from every branch, whose expiry
     * date hasn't passed (same rule as getActivePostingsByBranchId), the ones ending soonest first.
     * The expiry date is filtered here, not in the query: equality on status + a range on expiryDate
     * would need a composite Firestore index. Which of these the app shows (e.g. only today's) is up to the app.
     */
    public List<PostingResponse> getActivePostings() {
        Timestamp now = Timestamp.now();

        return postingRepository.findAllByStatus(Posting.PostingStatus.ACTIVE).stream()
                .filter(posting -> posting.getExpiryDate().compareTo(now) > 0) //expiry still in the future
                .sorted(Comparator.comparing(Posting::getExpiryDate))         //pickup ending soonest first
                .map(PostingResponse::from)
                .toList();
    }

    /** Help function: finds the posting and checks that this restaurant owns it */
    private Posting findOwnedPosting(String postingId, String restaurantId) {
        Posting posting = postingRepository.findById(postingId)
                .orElseThrow(() -> new NotFoundException("Posting not found"));

        Ownership.requireRestaurant(posting.getRestaurantId(), restaurantId, "posting");
        return posting;
    }

    /**
     * java.time.Instant (DTO) -> Firestore's Timestamp (entity).
     * Firestore can't store java.time types, so the entity keeps a Timestamp built from the same seconds + nanoseconds.
     */
    private static Timestamp toTimestamp(Instant instant) {
        return Timestamp.ofTimeSecondsAndNanos(instant.getEpochSecond(), instant.getNano());
    }
}
