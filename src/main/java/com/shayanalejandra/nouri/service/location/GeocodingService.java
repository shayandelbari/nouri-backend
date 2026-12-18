package com.shayanalejandra.nouri.service.location;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shayanalejandra.nouri.config.GoogleMapsProperties;
import com.shayanalejandra.nouri.entity.shared.Location;
import com.shayanalejandra.nouri.exception.BadRequestException;
import com.shayanalejandra.nouri.exception.GeocodingProviderException;

import lombok.RequiredArgsConstructor;

/**
 * The only class that talks to Google's Geocoding API: turns a typed address into a Place.
 * Done here and not in the apps, so the key stays on the server and nobody can send made-up coordinates.
 * Docs: https://developers.google.com/maps/documentation/geocoding/requests-geocoding
 */
@Service
@RequiredArgsConstructor
public class GeocodingService {

    private static final String NOT_FOUND =
            "We couldn't find this address. Include the street number, city and postal code";

    private final RestClient googleMapsClient; //created in GoogleMapsConfig
    private final GoogleMapsProperties googleMapsProperties;

    /**
     * The address as Google writes it ("2000 Rue Sainte-Catherine O, Montréal, QC H3H 2T2, Canada"), with its coordinates,
     * neighbourhood and street.
     * 400 if Google can't find it in Canada, or only finds the area (a city, or a street without the number);
     * 502 if Google doesn't answer or refuses the call.
     */
    public Place locate(String address) {
        GeocodeResponse response = askGoogle(address);

        if ("ZERO_RESULTS".equals(response.status())) {
            throw new BadRequestException(NOT_FOUND);
        }
        //Google answers 200 even for a wrong key (REQUEST_DENIED) or too many calls (OVER_QUERY_LIMIT)
        if (!"OK".equals(response.status()) || response.results() == null || response.results().isEmpty()) {
            throw new GeocodingProviderException(
                    "Geocoding API answered " + response.status() + ": " + response.errorMessage());
        }

        Result best = response.results().getFirst(); //sorted by Google, best match first
        if (!isExact(best)) {
            throw new BadRequestException(NOT_FOUND);
        }
        Point point = best.geometry().location();
        //Google's version is complete and spelled right; what was typed is only a fallback
        String cleanAddress = best.formattedAddress() != null ? best.formattedAddress() : address;
        Location location = new Location(cleanAddress, point.lat(), point.lng(), null); //geohash: not used yet
        return new Place(location, area(best), street(best));
    }

    /** Help function: the smallest named area Google gives. Not every address has a neighbourhood, so the next best is used */
    private static String area(Result result) {
        return Stream.of("neighborhood", "sublocality", "locality") //neighbourhood, borough, city
                .map(type -> result.part(type))
                .filter(Objects::nonNull)
                .map(AddressPart::longName)
                .findFirst()
                .orElse(null);
    }

    /** Help function: "2000 Rue Sainte-Catherine O", or null if Google doesn't give a street */
    private static String street(Result result) {
        AddressPart number = result.part("street_number");
        AddressPart street = result.part("route");
        if (street == null) {
            return null;
        }
        return number == null ? street.shortName() : number.shortName() + " " + street.shortName();
    }

    /** Help function: the HTTP call. {address} and the others are filled in and escaped by RestClient */
    private GeocodeResponse askGoogle(String address) {
        GeocodeResponse response;
        try {
            response = googleMapsClient.get()
                    .uri("/maps/api/geocode/json?address={address}&components={components}&key={key}",
                            address, "country:CA", googleMapsProperties.apiKey())
                    .retrieve() //throws RestClientException for a 4xx/5xx answer
                    .body(GeocodeResponse.class);
        } catch (RestClientException e) {
            throw new GeocodingProviderException("Could not call the Geocoding API", e);
        }
        if (response == null) {
            throw new GeocodingProviderException("The Geocoding API sent an empty answer");
        }
        return response;
    }

    /**
     * Help function: Google always tries to answer something, so a misspelled street can come back as "Montreal".
     * location_type says how precise the point is:
     *   ROOFTOP, RANGE_INTERPOLATED: a building -> accepted
     *   GEOMETRIC_CENTER: the middle of something, like a mall or a street -> only if it matched the whole address
     *   APPROXIMATE: an area, like a city or postal code -> refused
     */
    private static boolean isExact(Result result) {
        return switch (result.geometry().locationType()) {
            case "ROOFTOP", "RANGE_INTERPOLATED" -> true;
            case "GEOMETRIC_CENTER" -> !result.partialMatch();
            default -> false;
        };
    }

    //-- The parts of Google's JSON we read. @JsonProperty: the name in the JSON when it isn't camelCase --

    record GeocodeResponse(
            String status,
            @JsonProperty("error_message") String errorMessage, //only when status isn't OK
            List<Result> results
    ) {}

    record Result(
            @JsonProperty("formatted_address") String formattedAddress,
            @JsonProperty("address_components") List<AddressPart> parts,
            Geometry geometry,
            @JsonProperty("partial_match") Boolean partial //missing (null) when the whole address matched
    ) {
        boolean partialMatch() {
            return Boolean.TRUE.equals(partial);
        }

        /** The part with this type, or null. Google can leave any part out */
        AddressPart part(String type) {
            return parts == null ? null : parts.stream()
                    .filter(part -> part.types() != null && part.types().contains(type))
                    .findFirst()
                    .orElse(null);
        }
    }

    /** One piece of the address. types says what it is: "route", "neighborhood", "postal_code"... */
    record AddressPart(
            @JsonProperty("long_name") String longName,   //"Rue Sainte-Catherine Ouest"
            @JsonProperty("short_name") String shortName, //"Rue Sainte-Catherine O", as in formatted_address
            List<String> types
    ) {}

    record Geometry(Point location, @JsonProperty("location_type") String locationType) {}

    record Point(double lat, double lng) {}
}
