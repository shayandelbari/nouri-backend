package com.shayanalejandra.nouri.service.location;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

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

        assertThat(geocodingService.locate(ADDRESS)).isEqualTo(new Location(GOOGLE_ADDRESS, 45.49, -73.58, null));
        google.verify();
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

    private static String result(String locationType, boolean partialMatch) {
        return """
                { "status": "OK", "results": [ {
                    "formatted_address": "%s",
                    "partial_match": %s,
                    "geometry": { "location": { "lat": 45.49, "lng": -73.58 }, "location_type": "%s" }
                } ] }
                """.formatted(GOOGLE_ADDRESS, partialMatch, locationType);
    }
}
