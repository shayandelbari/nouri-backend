package com.shayanalejandra.nouri.service.restaurant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.shayanalejandra.nouri.dto.branch.BranchRequest;
import com.shayanalejandra.nouri.entity.restaurant.Branch;
import com.shayanalejandra.nouri.entity.restaurant.Restaurant;
import com.shayanalejandra.nouri.entity.shared.Location;
import com.shayanalejandra.nouri.exception.BadRequestException;
import com.shayanalejandra.nouri.repository.catalogue.PostingRepository;
import com.shayanalejandra.nouri.repository.restaurant.BranchRepository;
import com.shayanalejandra.nouri.service.location.GeocodingService;
import com.shayanalejandra.nouri.service.location.Place;

/** Unit tests for a branch's address (when it's looked up, and when it isn't) and the name that comes from it. */
@ExtendWith(MockitoExtension.class)
class BranchServiceTest {

    private static final String OWNER = "restaurant-1";
    private static final String BRANCH = "branch-1";
    private static final Location OLD = new Location("1 Old St, Montreal", 45.1, -73.1, null);
    private static final Location NEW = new Location("2 New St, Montreal", 45.2, -73.2, null);

    @Mock
    private BranchRepository branchRepository;
    @Mock
    private PostingRepository postingRepository;
    @Mock
    private RestaurantService restaurantService;
    @Mock
    private GeocodingService geocodingService;

    @InjectMocks
    private BranchService branchService;

    @Test
    void createBranch_savesTheCoordinatesOfTheTrimmedAddress() {
        when(restaurantService.getMyRestaurantEntity(OWNER)).thenReturn(restaurant());
        when(geocodingService.locate(NEW.getAddress())).thenReturn(new Place(NEW, "Mile End", "2 New St"));
        when(branchRepository.save(any(Branch.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(branchService.createBranch(OWNER, request("  " + NEW.getAddress() + " ")).location()).isEqualTo(NEW);
    }

    @Test
    void createBranch_addressNotFound_savesNothing() {
        when(restaurantService.getMyRestaurantEntity(OWNER)).thenReturn(restaurant());
        when(geocodingService.locate("nowhere")).thenThrow(new BadRequestException("We couldn't find this address"));

        assertThatThrownBy(() -> branchService.createBranch(OWNER, request("nowhere")))
                .isInstanceOf(BadRequestException.class);
        verify(branchRepository, never()).save(any(Branch.class));
    }

    @Test
    void updateBranch_sameAddress_isNotLookedUpAgain() {
        when(branchRepository.findById(BRANCH)).thenReturn(Optional.of(branch(OLD)));
        when(branchRepository.save(any(Branch.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(branchService.updateBranch(BRANCH, request(OLD.getAddress()), OWNER).location()).isEqualTo(OLD);
        verifyNoInteractions(geocodingService);
    }

    @Test
    void updateBranch_sameAddressWithoutCoordinates_isLookedUp() {
        //A branch saved before addresses were looked up
        when(branchRepository.findById(BRANCH))
                .thenReturn(Optional.of(branch(new Location(NEW.getAddress(), null, null, null))));
        when(geocodingService.locate(NEW.getAddress())).thenReturn(new Place(NEW, "Mile End", "2 New St"));
        when(branchRepository.save(any(Branch.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(branchService.updateBranch(BRANCH, request(NEW.getAddress()), OWNER).location()).isEqualTo(NEW);
    }

    @Test
    void createBranch_isNamedAfterItsArea() {
        assertThat(nameOfNewBranch(new Place(NEW, "Mile End", "2 New St"))).isEqualTo("Mile End");
    }

    @Test
    void createBranch_areaAlreadyUsed_addsTheStreet() {
        when(branchRepository.findAllByRestaurantId(OWNER)).thenReturn(List.of(named("Mile End")));

        assertThat(nameOfNewBranch(new Place(NEW, "Mile End", "2 New St"))).isEqualTo("Mile End (2 New St)");
    }

    @Test
    void createBranch_withoutAnArea_isNamedAfterItsStreet() {
        assertThat(nameOfNewBranch(new Place(NEW, null, "2 New St"))).isEqualTo("2 New St");
    }

    @Test
    void updateBranch_sameAddress_keepsItsName() {
        when(branchRepository.findById(BRANCH)).thenReturn(Optional.of(named("Mile End")));
        when(branchRepository.save(any(Branch.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(branchService.updateBranch(BRANCH, request(OLD.getAddress()), OWNER).name()).isEqualTo("Mile End");
    }

    @Test
    void updateBranch_newAddressInTheSameArea_doesNotClashWithItself() {
        Branch branch = named("Mile End");
        when(branchRepository.findById(BRANCH)).thenReturn(Optional.of(branch));
        when(branchRepository.findAllByRestaurantId(OWNER)).thenReturn(List.of(branch));
        when(geocodingService.locate(NEW.getAddress())).thenReturn(new Place(NEW, "Mile End", "2 New St"));
        when(branchRepository.save(any(Branch.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(branchService.updateBranch(BRANCH, request(NEW.getAddress()), OWNER).name()).isEqualTo("Mile End");
    }

    /** Help function: creates a branch at a place, and gives the name it got */
    private String nameOfNewBranch(Place place) {
        when(restaurantService.getMyRestaurantEntity(OWNER)).thenReturn(restaurant());
        when(geocodingService.locate(NEW.getAddress())).thenReturn(place);
        when(branchRepository.save(any(Branch.class))).thenAnswer(invocation -> invocation.getArgument(0));
        return branchService.createBranch(OWNER, request(NEW.getAddress())).name();
    }

    private static Branch named(String name) {
        Branch branch = branch(OLD);
        branch.setName(name);
        return branch;
    }

    private static BranchRequest request(String address) {
        return new BranchRequest(new BranchRequest.LocationRequest(address), null, null, null);
    }

    private static Restaurant restaurant() {
        Restaurant restaurant = new Restaurant();
        restaurant.setId(OWNER);
        restaurant.setName("Resto");
        return restaurant;
    }

    private static Branch branch(Location location) {
        Branch branch = new Branch();
        branch.setId(BRANCH);
        branch.setRestaurantId(OWNER);
        branch.setLocation(location);
        return branch;
    }
}
