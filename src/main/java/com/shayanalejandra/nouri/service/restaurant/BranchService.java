package com.shayanalejandra.nouri.service.restaurant;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;

import com.shayanalejandra.nouri.dto.branch.BranchRequest;
import com.shayanalejandra.nouri.dto.branch.BranchResponse;
import com.shayanalejandra.nouri.entity.restaurant.Branch;
import com.shayanalejandra.nouri.entity.restaurant.Restaurant;
import com.shayanalejandra.nouri.entity.restaurant.SpecialHours;
import com.shayanalejandra.nouri.entity.restaurant.WorkingHours;
import com.shayanalejandra.nouri.entity.shared.Location;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.security.Ownership;
import com.shayanalejandra.nouri.repository.catalogue.PostingRepository;
import com.shayanalejandra.nouri.repository.restaurant.BranchRepository;
import com.shayanalejandra.nouri.service.location.GeocodingService;
import com.shayanalejandra.nouri.service.location.Place;

import lombok.RequiredArgsConstructor;

/**
 * Branches (branches/{id}): the places where a restaurant's food is picked up.
 * restaurantId is always the caller's uid from the verified token, so a restaurant only changes its own branches.
 * Branches are never deleted (postings and orders point at them): they're CLOSED instead.
 * Nobody types a branch's name: it comes from its address, like "Mile End". Apps show "{restaurantName} - {name}".
 * Status: OPEN <-> TEMPORARILY_CLOSED, and CLOSED (permanent, can be reopened by the owner).
 */
@Service
@RequiredArgsConstructor
public class BranchService {

    private final BranchRepository branchRepository;
    private final PostingRepository postingRepository;
    private final RestaurantService restaurantService;
    private final GeocodingService geocodingService;

    /** Creates an OPEN branch for the caller's restaurant. 404 if the caller has no restaurant profile, 400 if its address isn't found. */
    public BranchResponse createBranch(String restaurantId, BranchRequest request) {
        Restaurant restaurant = restaurantService.getMyRestaurantEntity(restaurantId);

        Branch branch = new Branch();
        branch.setRestaurantId(restaurant.getId());
        branch.setRestaurantName(restaurant.getName()); //copied, so branch lists don't need another lookup
        applyRequest(branch, request);
        //status stays OPEN (the entity's default)

        //save(): no id yet, so Firestore generates one
        return BranchResponse.from(branchRepository.save(branch));
    }

    /** Replaces the editable fields of one of the caller's branches. 403 if it's another restaurant's, 400 if a new address isn't found. */
    public BranchResponse updateBranch(String branchId, BranchRequest request, String restaurantId) {
        Branch branch = getOwnedBranch(branchId, restaurantId);
        applyRequest(branch, request);
        return BranchResponse.from(branchRepository.save(branch));
    }

    /**
     * Changes the branch's status. Closing it (TEMPORARILY_CLOSED or CLOSED) is refused (409)
     * while it has DRAFT or ACTIVE postings: clients could still order food nobody will hand over
     */
    public BranchResponse setBranchStatus(String branchId, Branch.BranchStatus status, String restaurantId) {
        Branch branch = getOwnedBranch(branchId, restaurantId);

        if (status != Branch.BranchStatus.OPEN && postingRepository.existsOpenByBranchId(branchId)) {
            throw new ConflictException("Cancel this branch's draft and active postings before closing it");
        }
        branch.setStatus(status);
        return BranchResponse.from(branchRepository.save(branch));
    }

    /** Owner: all of its branches, in every status. */
    public List<BranchResponse> getMyBranches(String restaurantId) {
        return branchRepository.findAllByRestaurantId(restaurantId).stream()
                .map(BranchResponse::from)
                .toList();
    }

    /** Clients: an APPROVED restaurant's branches that aren't permanently CLOSED. 404 if the restaurant isn't approved. */
    public List<BranchResponse> getBranchesByRestaurantId(String restaurantId) {
        restaurantService.getApprovedRestaurantEntity(restaurantId);

        return branchRepository.findAllByRestaurantId(restaurantId).stream()
                .filter(branch -> branch.getStatus() != Branch.BranchStatus.CLOSED)
                .map(BranchResponse::from)
                .toList();
    }

    /** One branch, in any status (e.g. to show it on an order or a favorite). 404 if it doesn't exist. */
    public BranchResponse getBranch(String branchId) {
        return BranchResponse.from(branchRepository.findById(branchId)
                .orElseThrow(() -> new NotFoundException("Branch not found")));
    }


    /** Finds the branch and checks that this restaurant owns it: 404 if missing, 403 if another restaurant's. Also used by PostingService. */
    public Branch getOwnedBranch(String branchId, String restaurantId) {
        Branch branch = branchRepository.findById(branchId)
                .orElseThrow(() -> new NotFoundException("Branch not found"));

        Ownership.requireRestaurant(branch.getRestaurantId(), restaurantId, "branch");
        return branch;
    }

    /**
     * Help function: copies the request into the entity (shared by create and update).
     * LocalTime/LocalDate.toString() give "HH:mm" and "yyyy-MM-dd", the formats the entity stores
     */
    private void applyRequest(Branch branch, BranchRequest request) {
        applyAddress(branch, request.location().address().trim());
        branch.setPhone(request.phone());

        //null list = no hours yet; map() turns each request record into the embedded entity
        List<WorkingHours> workingHours = request.workingHours() == null ? new ArrayList<>()
                : request.workingHours().stream()
                .map(hours -> new WorkingHours(hours.dayOfWeek(),
                        hours.startTime().toString(), hours.endTime().toString(),
                        toText(hours.validStartDate()), toText(hours.validEndDate())))
                .toList();

        List<SpecialHours> specialHours = request.specialHours() == null ? new ArrayList<>()
                : request.specialHours().stream()
                .map(hours -> new SpecialHours(hours.date().toString(), hours.closed(),
                        toText(hours.startTime()), toText(hours.endTime()), hours.reason()))
                .toList();

        //new ArrayList: toList() gives a read-only list, and the entity's lists should stay editable
        branch.setWorkingHours(new ArrayList<>(workingHours));
        branch.setSpecialHours(new ArrayList<>(specialHours));
    }

    /**
     * Help function: sets the address with its coordinates, and the name that comes from it.
     * Every lookup is a paid call to Google, so an address that hasn't changed keeps its coordinates and name
     */
    private void applyAddress(Branch branch, String address) {
        Location current = branch.getLocation(); //null for a new branch
        if (current != null && current.getLat() != null && current.getLng() != null
                && address.equals(current.getAddress())) {
            return;
        }
        Place place = geocodingService.locate(address);
        branch.setLocation(place.location());
        branch.setName(nameFor(branch, place));
    }

    /**
     * Help function: "Mile End". If the restaurant already has a branch called that, the street is added:
     * "Mile End (5000 Boul. Saint-Laurent)". Without an area it's the street, and without both, the whole address
     */
    private String nameFor(Branch branch, Place place) {
        if (place.area() == null) {
            return place.street() != null ? place.street() : place.location().getAddress();
        }
        boolean taken = branchRepository.findAllByRestaurantId(branch.getRestaurantId()).stream()
                .filter(other -> !other.getId().equals(branch.getId())) //not itself, when editing
                .anyMatch(other -> place.area().equalsIgnoreCase(other.getName()));

        return taken && place.street() != null ? place.area() + " (" + place.street() + ")" : place.area();
    }

    /** Help function: optional date/time -> its String, or null */
    private static String toText(Object value) {
        return value == null ? null : value.toString();
    }
}
