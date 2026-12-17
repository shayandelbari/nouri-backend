package com.shayanalejandra.nouri.service.feedback;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.google.cloud.Timestamp;
import com.shayanalejandra.nouri.dto.report.ReportRequest;
import com.shayanalejandra.nouri.entity.feedback.Report;
import com.shayanalejandra.nouri.entity.identity.User;
import com.shayanalejandra.nouri.entity.notification.Notification.NotificationType;
import com.shayanalejandra.nouri.entity.restaurant.Restaurant;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.feedback.ReportRepository;
import com.shayanalejandra.nouri.repository.identity.UserRepository;
import com.shayanalejandra.nouri.repository.restaurant.RestaurantRepository;
import com.shayanalejandra.nouri.service.notification.NotificationService;

/** Unit tests for reports: deidentified, one per client, and admins only hear about it above the limit. */
@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    private static final String CLIENT = "client-1";
    private static final String RESTAURANT = "restaurant-1";
    private static final String REPORT_ID = ReportRepository.idFor(CLIENT, RESTAURANT);
    private static final ReportRequest REQUEST =
            new ReportRequest(RESTAURANT, Report.ReportTypes.FOOD_SAFETY, "Mouldy bread");

    @Mock
    private ReportRepository reportRepository;
    @Mock
    private RestaurantRepository restaurantRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private ReportService reportService;

    @Test
    void createReport_doesNotStoreWhoSentIt() {
        restaurantIs(Restaurant.RestaurantStatus.APPROVED);
        when(reportRepository.findAllOpenByRestaurantId(RESTAURANT)).thenReturn(reports(1));

        reportService.createReport(CLIENT, REQUEST);

        ArgumentCaptor<Report> saved = ArgumentCaptor.forClass(Report.class);
        verify(reportRepository).save(saved.capture());
        assertThat(saved.getValue().toString()).doesNotContain(CLIENT);
        assertThat(saved.getValue().getId()).isEqualTo(REPORT_ID);
    }

    @Test
    void createReport_twice_isConflict() {
        restaurantIs(Restaurant.RestaurantStatus.APPROVED);
        when(reportRepository.findById(REPORT_ID)).thenReturn(Optional.of(new Report())); //OPEN by default

        assertThatThrownBy(() -> reportService.createReport(CLIENT, REQUEST)).isInstanceOf(ConflictException.class);
        verify(reportRepository, never()).save(any(Report.class));
    }

    @Test
    void createReport_afterTheLastOneWasResolved_isAllowed() {
        restaurantIs(Restaurant.RestaurantStatus.APPROVED);
        Report resolved = new Report();
        resolved.setStatus(Report.ReportStatus.RESOLVED);
        when(reportRepository.findById(REPORT_ID)).thenReturn(Optional.of(resolved));

        reportService.createReport(CLIENT, REQUEST);

        verify(reportRepository).save(any(Report.class));
    }

    @Test
    void createReport_suspendedRestaurant_isNotFound() {
        restaurantIs(Restaurant.RestaurantStatus.SUSPENDED);

        assertThatThrownBy(() -> reportService.createReport(CLIENT, REQUEST)).isInstanceOf(NotFoundException.class);
        verifyNoInteractions(reportRepository);
    }

    @Test
    void thirdReport_tellsNobody() {
        restaurantIs(Restaurant.RestaurantStatus.APPROVED);
        when(reportRepository.findAllOpenByRestaurantId(RESTAURANT)).thenReturn(reports(3));

        reportService.createReport(CLIENT, REQUEST);

        verifyNoInteractions(notificationService);
    }

    @Test
    void fourthAndFifthReport_useTheSameEventKey_soAdminsAreToldOnce() {
        restaurantIs(Restaurant.RestaurantStatus.APPROVED);
        User admin = new User();
        admin.setId("admin-1");
        when(userRepository.findAllByRole(User.UserRole.ADMIN)).thenReturn(List.of(admin));
        when(reportRepository.findAllOpenByRestaurantId(RESTAURANT)).thenReturn(reports(4), reports(5));

        reportService.createReport(CLIENT, REQUEST);
        reportService.createReport("client-2", REQUEST);

        //notifyOnce ignores the second call because the key is the same
        verify(notificationService, times(2)).notifyOnce(eq("restaurant-1_1000"), eq("admin-1"),
                eq(NotificationType.RESTAURANT_FLAGGED), any(), any(), any());
    }

    @Test
    void getFlaggedRestaurants_onlyAboveTheLimit() {
        List<Report> open = new ArrayList<>(reports(4));
        Report other = new Report();
        other.setRestaurantId("restaurant-2"); //one report only
        open.add(other);
        when(reportRepository.findAllOpen()).thenReturn(open);
        when(restaurantRepository.findAllByIds(anyCollection()))
                .thenReturn(Map.of(RESTAURANT, restaurant(Restaurant.RestaurantStatus.APPROVED)));

        var flagged = reportService.getFlaggedRestaurants();

        assertThat(flagged).hasSize(1);
        assertThat(flagged.getFirst().restaurantId()).isEqualTo(RESTAURANT);
        assertThat(flagged.getFirst().reportCount()).isEqualTo(4);
    }

    // -- help functions --

    private void restaurantIs(Restaurant.RestaurantStatus status) {
        when(restaurantRepository.findById(RESTAURANT)).thenReturn(Optional.of(restaurant(status)));
    }

    private static Restaurant restaurant(Restaurant.RestaurantStatus status) {
        Restaurant restaurant = new Restaurant();
        restaurant.setId(RESTAURANT);
        restaurant.setName("Resto");
        restaurant.setStatus(status);
        return restaurant;
    }

    /** Help function: this many open reports, sent at second 1000, 1001, 1002... */
    private static List<Report> reports(int count) {
        return IntStream.range(0, count).mapToObj(i -> {
            Report report = new Report();
            report.setRestaurantId(RESTAURANT);
            report.setCreatedAt(Timestamp.ofTimeSecondsAndNanos(1000 + i, 0));
            return report;
        }).toList();
    }
}
