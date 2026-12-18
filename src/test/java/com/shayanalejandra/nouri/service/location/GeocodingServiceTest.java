package com.shayanalejandra.nouri.service.location;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

import com.shayanalejandra.nouri.config.GoogleMapsProperties;
import com.shayanalejandra.nouri.entity.shared.Location;
import com.shayanalejandra.nouri.exception.BadRequestException;
import com.shayanalejandra.nouri.exception.GeocodingProviderException;

/** Unit tests for the address lookup. MockRestServiceServer plays Google, so no real call is made. */
class GeocodingServiceTest {

    private static final String ADDRESS = "2000 rue Sainte-Catherine O, Montreal";
    private static final String GOOGLE_ADDRESS = "2000 Rue Sainte-Catherine O, Montréal, QC H3H 2T2, Canada";

    private MockRestServiceServer google;
    private GeocodingService geocodingService;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://maps.test");
        google = MockRestServiceServer.bindTo(builder).build();
        geocodingService = new GeocodingService(builder.build(), new GoogleMapsProperties("test-key"));
    }

    @Test
    void locate_building_returnsItsCoordinates_andTheAddressAsGoogleWritesIt() {
        googleAnswers(result("ROOFTOP", false));

        assertThat(geocodingService.locate(ADDRESS).location())
                .isEqualTo(new Location(GOOGLE_ADDRESS, 45.49, -73.58, null));
        google.verify();
    }

    @Test
    void locate_givesTheNeighbourhoodBeforeTheBorough_andTheStreet() {
        googleAnswers(result("ROOFTOP", false, part("2000", "street_number"), part("Rue Sainte-Catherine O", "route"),
                part("Shaughnessy Village", "neighborhood"), part("Ville-Marie", "sublocality"), part("Montréal", "locality")));

        Place place = geocodingService.locate(ADDRESS);

        assertThat(place.area()).isEqualTo("Shaughnessy Village");
        assertThat(place.street()).isEqualTo("2000 Rue Sainte-Catherine O");
    }

    @Test
    void locate_withoutANeighbourhood_givesTheBorough() {
        googleAnswers(result("ROOFTOP", false, part("Montréal", "locality"), part("Ville-Marie", "sublocality")));

        assertThat(geocodingService.locate(ADDRESS).area()).isEqualTo("Ville-Marie");
    }

    @Test
    void locate_withoutAnyParts_givesNoAreaOrStreet() {
        googleAnswers(result("ROOFTOP", false));

        Place place = geocodingService.locate(ADDRESS);

        assertThat(place.area()).isNull();
        assertThat(place.street()).isNull();
    }

    @Test
    void locate_onlyTheCityFound_isRefused() {
        googleAnswers(result("APPROXIMATE", true));

        assertThatThrownBy(() -> geocodingService.locate(ADDRESS)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void locate_streetFoundButNotTheNumber_isRefused() {
        googleAnswers(result("GEOMETRIC_CENTER", true));

        assertThatThrownBy(() -> geocodingService.locate(ADDRESS)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void locate_numberFound_isAccepted_evenIfTheRestOnlyPartlyMatched() {
        googleAnswers(result("GEOMETRIC_CENTER", true, part("2000", "street_number"), part("Rue Sainte-Catherine O", "route")));

        assertThat(geocodingService.locate(ADDRESS).street()).isEqualTo("2000 Rue Sainte-Catherine O");
    }

    @Test
    void locate_outsideMontreal_isRefused() {
        googleAnswers(result("ROOFTOP", false).replace("H3H 2T2", "M5H 2N2")); //Toronto

        assertThatThrownBy(() -> geocodingService.locate(ADDRESS))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("isn't in Montreal");
    }

    @Test
    void locate_laval_isRefused() {
        googleAnswers(result("ROOFTOP", false).replace("H3H 2T2", "H7T 1C8"));

        assertThatThrownBy(() -> geocodingService.locate(ADDRESS)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void locate_nothingFound_isRefused() {
        googleAnswers("{ \"status\": \"ZERO_RESULTS\", \"results\": [] }");

        assertThatThrownBy(() -> geocodingService.locate(ADDRESS)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void locate_wrongKey_isOurProblem_notTheCallers() {
        googleAnswers("{ \"status\": \"REQUEST_DENIED\", \"error_message\": \"Invalid key\", \"results\": [] }");

        assertThatThrownBy(() -> geocodingService.locate(ADDRESS))
                .isInstanceOf(GeocodingProviderException.class)
                .hasMessageContaining("REQUEST_DENIED");
    }

    @Test
    void locate_googleIsDown_isAProviderError() {
        googleAnswers(withServerError());

        assertThatThrownBy(() -> geocodingService.locate(ADDRESS)).isInstanceOf(GeocodingProviderException.class);
    }

    /** Help functions: what Google answers to the next call (which must carry our key) */
    private void googleAnswers(String json) {
        googleAnswers(withSuccess(json, MediaType.APPLICATION_JSON));
    }

    private void googleAnswers(ResponseCreator answer) {
        google.expect(queryParam("key", "test-key")).andRespond(answer);
    }

    private static String part(String name, String type) {
        return """
                { "long_name": "%s", "short_name": "%s", "types": ["%s", "political"] }""".formatted(name, name, type);
    }

    /** The postal code is always there; parts are the others */
    private static String result(String locationType, boolean partialMatch, String... parts) {
        String allParts = String.join(",", Stream.concat(Stream.of(part("H3H 2T2", "postal_code")), Stream.of(parts)).toList());
        return """
                { "status": "OK", "results": [ {
                    "formatted_address": "%s",
                    "address_components": [%s],
                    "partial_match": %s,
                    "geometry": { "location": { "lat": 45.49, "lng": -73.58 }, "location_type": "%s" }
                } ] }
                """.formatted(GOOGLE_ADDRESS, allParts, partialMatch, locationType);
    }
}
