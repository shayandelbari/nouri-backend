package com.shayanalejandra.nouri.service.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.shayanalejandra.nouri.entity.client.Favorite;
import com.shayanalejandra.nouri.entity.identity.User;
import com.shayanalejandra.nouri.entity.restaurant.Branch;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.DocumentAlreadyExistsException;
import com.shayanalejandra.nouri.exception.ForbiddenException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.client.FavoriteRepository;
import com.shayanalejandra.nouri.repository.restaurant.BranchRepository;
import com.shayanalejandra.nouri.service.identity.UserService;

/** Unit tests for favorites: client-only (profile required on every method), one favorite per branch. */
@ExtendWith(MockitoExtension.class)
class FavoriteServiceTest {

    private static final String CLIENT = "client-1";

    @Mock
    private FavoriteRepository favoriteRepository;
    @Mock
    private BranchRepository branchRepository;
    @Mock
    private UserService userService;

    @InjectMocks
    private FavoriteService favoriteService;

    @Test
    void addFavorite_noProfile_isForbidden() {
        when(userService.requireProfile(CLIENT, User.UserRole.CLIENT))
                .thenThrow(new ForbiddenException("Create your client profile first"));

        assertThatThrownBy(() -> favoriteService.addFavorite(CLIENT, "b1")).isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(branchRepository, favoriteRepository);
    }

    @Test
    void addFavorite_twice_isConflict() {
        Branch branch = new Branch();
        branch.setId("b1");
        when(branchRepository.findById("b1")).thenReturn(Optional.of(branch));
        when(favoriteRepository.create(eq("client-1_b1"), any(Favorite.class)))
                .thenThrow(new DocumentAlreadyExistsException("favorites/client-1_b1 already exists", null));

        assertThatThrownBy(() -> favoriteService.addFavorite(CLIENT, "b1")).isInstanceOf(ConflictException.class);
    }

    @Test
    void addFavorite_unknownBranch_isNotFound() {
        when(branchRepository.findById("b1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> favoriteService.addFavorite(CLIENT, "b1")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void getFavorites_restaurant_isForbidden_notAnEmptyList() {
        when(userService.requireProfile("restaurant-1", User.UserRole.CLIENT))
                .thenThrow(new ForbiddenException("Only a CLIENT account can do this"));

        assertThatThrownBy(() -> favoriteService.getFavorites("restaurant-1")).isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(favoriteRepository, branchRepository);
    }

    @Test
    void removeFavorite_restaurant_isForbidden() {
        when(userService.requireProfile("restaurant-1", User.UserRole.CLIENT))
                .thenThrow(new ForbiddenException("Only a CLIENT account can do this"));

        assertThatThrownBy(() -> favoriteService.removeFavorite("restaurant-1", "b1"))
                .isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(favoriteRepository);
    }

    @Test
    void getFavorites_client_returnsFavoritesWithBranchNames() {
        Branch branch = new Branch();
        branch.setId("b1");
        branch.setName("Downtown");
        when(favoriteRepository.findAllByClientId(CLIENT)).thenReturn(List.of(new Favorite(CLIENT, "b1", "r1")));
        when(branchRepository.findAllByIds(List.of("b1"))).thenReturn(Map.of("b1", branch));

        assertThat(favoriteService.getFavorites(CLIENT)).singleElement()
                .satisfies(favorite -> assertThat(favorite.branchName()).isEqualTo("Downtown"));
        verify(userService).requireProfile(CLIENT, User.UserRole.CLIENT);
    }

    @Test
    void removeFavorite_notAFavorite_isNotFound() {
        when(favoriteRepository.existsById("client-1_b1")).thenReturn(false);

        assertThatThrownBy(() -> favoriteService.removeFavorite(CLIENT, "b1")).isInstanceOf(NotFoundException.class);
        verify(favoriteRepository, never()).deleteById(any());
    }
}
