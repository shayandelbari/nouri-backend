package com.shayanalejandra.nouri.service.feedback;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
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
import com.shayanalejandra.nouri.entity.order.Transaction;
import com.shayanalejandra.nouri.entity.restaurant.Restaurant;
import com.shayanalejandra.nouri.exception.BadRequestException;
import com.shayanalejandra.nouri.exception.ConflictException;
import com.shayanalejandra.nouri.exception.DocumentAlreadyExistsException;
import com.shayanalejandra.nouri.exception.ForbiddenException;
import com.shayanalejandra.nouri.exception.NotFoundException;
import com.shayanalejandra.nouri.repository.feedback.ReportRepository;
import com.shayanalejandra.nouri.repository.identity.UserRepository;
import com.shayanalejandra.nouri.repository.order.TransactionRepository;
import com.shayanalejandra.nouri.repository.restaurant.RestaurantRepository;
import com.shayanalejandra.nouri.service.notification.NotificationService;

/**
 * Unit tests for reports: one per picked-up order (like reviews), deidentified,
 * and admins only hear about it above the limit of different clients.
 */
@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    private static final String CLIENT = "client-1";
    private static final String RESTAURANT = "restaurant-1";
    private static final String BRANCH = "branch-1";
    private static final String ORDER = "order-1";
    private static final String REPORT_ID = ReportRepository.idFor(CLIENT, ORDER);
    private static final ReportRequest REQUEST =
            new ReportRequest(ORDER, Report.ReportTypes.FOOD_SAFETY, "Mouldy bread");

    @Mock
    private ReportRepository reportRepository;
    @Mock
    private RestaurantRepository restaurantRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private NotificationService notificationService;
    @Mock
    private TransactionRepository transactionRepository;

    @InjectMocks
    private ReportService reportService;

    // -- createReport --

    @Test
    void createReport_doesNotStoreWhoSentIt_norTheOrder() {
        orderIs(CLIENT, Transaction.TransactionStatus.PICKED_UP);
        restaurantIs(Restaurant.RestaurantStatus.APPROVED);
        when(reportRepository.findAllOpenByRestaurantId(RESTAURANT)).thenReturn(reports(1));

        reportService.createReport(CLIENT, REQUEST);

        ArgumentCaptor<Report> saved = ArgumentCaptor.forClass(Report.class);
        verify(reportRepository).create(eq(REPORT_ID), saved.capture());
        assertThat(saved.getValue().toString()).doesNotContain(CLIENT).doesNotContain(ORDER);
        assertThat(saved.getValue().getBranchId()).isEqualTo(BRANCH);
        assertThat(saved.getValue().getReporterKey()).isEqualTo(ReportRepository.idFor(CLIENT, RESTAURANT));
    }

    @Test
    void createReport_sameOrderTwice_isConflict() {
        orderIs(CLIENT, Transaction.TransactionStatus.PICKED_UP);
        restaurantIs(Restaurant.RestaurantStatus.APPROVED);
        when(reportRepository.create(eq(REPORT_ID), any(Report.class)))
                .thenThrow(new DocumentAlreadyExistsException("reports/" + REPORT_ID + " already exists", null));

        assertThatThrownBy(() -> reportService.createReport(CLIENT, REQUEST)).isInstanceOf(ConflictException.class);
        verifyNoInteractions(notificationService);
    }

    @Test
    void createReport_notPickedUp_isConflict() {
        orderIs(CLIENT, Transaction.TransactionStatus.CANCELLED);

        assertThatThrownBy(() -> reportService.createReport(CLIENT, REQUEST)).isInstanceOf(ConflictException.class);
        verifyNoInteractions(reportRepository);
    }

    @Test
    void createReport_anotherClientsOrder_isForbidden() {
        orderIs("client-2", Transaction.TransactionStatus.PICKED_UP);

        assertThatThrownBy(() -> reportService.createReport(CLIENT, REQUEST)).isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(reportRepository);
    }

    @Test
    void createReport_noShow_isBadRequest_becauseItsForRestaurants() {
        ReportRequest noShow = new ReportRequest(ORDER, Report.ReportTypes.NO_SHOW, "Closed");

        assertThatThrownBy(() -> reportService.createReport(CLIENT, noShow)).isInstanceOf(BadRequestException.class);
        verifyNoInteractions(transactionRepository, reportRepository);
    }

    @Test
    void createReport_suspendedRestaurant_isNotFound() {
        orderIs(CLIENT, Transaction.TransactionStatus.PICKED_UP);
        restaurantIs(Restaurant.RestaurantStatus.SUSPENDED);

        assertThatThrownBy(() -> reportService.createReport(CLIENT, REQUEST)).isInstanceOf(NotFoundException.class);
        verify(reportRepository, never()).create(anyString(), any(Report.class));
    }

    // -- flagging --

    @Test
    void thirdClient_tellsNobody() {
        orderIs(CLIENT, Transaction.TransactionStatus.PICKED_UP);
        restaurantIs(Restaurant.RestaurantStatus.APPROVED);
        when(reportRepository.findAllOpenByRestaurantId(RESTAURANT)).thenReturn(reports(3));

        reportService.createReport(CLIENT, REQUEST);

        verifyNoInteractions(notificationService);
    }

    @Test
    void manyReportsFromOneClient_countAsOne() {
        orderIs(CLIENT, Transaction.TransactionStatus.PICKED_UP);
        restaurantIs(Restaurant.RestaurantStatus.APPROVED);
        List<Report> sameClient = reports(6);
        sameClient.forEach(report -> report.setReporterKey("same-client"));
        when(reportRepository.findAllOpenByRestaurantId(RESTAURANT)).thenReturn(sameClient);

        reportService.createReport(CLIENT, REQUEST);

        verifyNoInteractions(notificationService);
    }

    @Test
    void fourthAndFifthClient_useTheSameEventKey_soAdminsAreToldOnce() {
        orderIs(CLIENT, Transaction.TransactionStatus.PICKED_UP);
        restaurantIs(Restaurant.RestaurantStatus.APPROVED);
        User admin = new User();
        admin.setId("admin-1");
        when(userRepository.findAllByRole(User.UserRole.ADMIN)).thenReturn(List.of(admin));
        when(reportRepository.findAllOpenByRestaurantId(RESTAURANT)).thenReturn(reports(4), reports(5));

        reportService.createReport(CLIENT, REQUEST);
        reportService.createReport(CLIENT, REQUEST);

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

    // -- getMyReportedTransactionIds --

    @Test
    void getMyReportedTransactionIds_onlyPickedUpOrdersWithAReport() {
        Transaction reported = transaction(ORDER, CLIENT, Transaction.TransactionStatus.PICKED_UP);
        Transaction notReported = transaction("order-2", CLIENT, Transaction.TransactionStatus.PICKED_UP);
        Transaction cancelled = transaction("order-3", CLIENT, Transaction.TransactionStatus.CANCELLED);
        when(transactionRepository.findAllByClientId(CLIENT)).thenReturn(List.of(reported, notReported, cancelled));
        when(reportRepository.existsById(REPORT_ID)).thenReturn(true);
        when(reportRepository.existsById(ReportRepository.idFor(CLIENT, "order-2"))).thenReturn(false);

        assertThat(reportService.getMyReportedTransactionIds(CLIENT)).containsExactly(ORDER);
    }

    // -- help functions --

    private void orderIs(String clientId, Transaction.TransactionStatus status) {
        when(transactionRepository.findById(ORDER)).thenReturn(Optional.of(transaction(ORDER, clientId, status)));
    }

    private static Transaction transaction(String id, String clientId, Transaction.TransactionStatus status) {
        Transaction transaction = new Transaction();
        transaction.setId(id);
        transaction.setClientId(clientId);
        transaction.setRestaurantId(RESTAURANT);
        transaction.setBranchId(BRANCH);
        transaction.setStatus(status);
        return transaction;
    }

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

    /** Help function: this many open reports from different clients, sent at second 1000, 1001, 1002... */
    private static List<Report> reports(int count) {
        return new ArrayList<>(IntStream.range(0, count).mapToObj(i -> {
            Report report = new Report();
            report.setRestaurantId(RESTAURANT);
            report.setReporterKey("client-" + i);
            report.setCreatedAt(Timestamp.ofTimeSecondsAndNanos(1000 + i, 0));
            return report;
        }).toList());
    }
}
