package com.exercise.api;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.Duration;
import java.util.List;

@Component
class PropertyClient {
    record User(int id, String name, long createdAt, long updatedAt) {}
    record Listing(int id, int userId, String listingType, int price, long createdAt, long updatedAt) {}
    record UserResponse(User user) {}
    record ListingResponse(Listing listing) {}
    record ListingsResponse(List<Listing> listings) {}

    private final RestTemplate http;
    private final String usersUrl;
    private final String listingsUrl;

    PropertyClient(RestTemplateBuilder builder, @Value("${services.users}") String usersBase,
                   @Value("${services.listings}") String listingsBase) {
        http = builder.setConnectTimeout(Duration.ofSeconds(2)).setReadTimeout(Duration.ofSeconds(5)).build();
        usersUrl = usersBase + "/users";
        listingsUrl = listingsBase + "/listings";
    }

    User user(int id) {
        return http.getForObject(usersUrl + "/{id}", UserResponse.class, id).user();
    }

    List<Listing> listings(int pageNum, int pageSize, Integer userId) {
        var url = UriComponentsBuilder.fromHttpUrl(listingsUrl)
                .queryParam("pageNum", pageNum).queryParam("pageSize", pageSize);
        if (userId != null) {
            url.queryParam("userId", userId);
        }
        return http.getForObject(url.build().toUri(), ListingsResponse.class).listings();
    }

    UserResponse createUser(String name) {
        var form = new LinkedMultiValueMap<String, String>();
        form.add("name", name);
        return http.postForObject(usersUrl, form, UserResponse.class);
    }

    ListingResponse createListing(int userId, String listingType, int price) {
        try {
            user(userId);
        } catch (HttpClientErrorException.NotFound e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        }
        var form = new LinkedMultiValueMap<String, String>();
        form.add("userId", Integer.toString(userId));
        form.add("listingType", listingType);
        form.add("price", Integer.toString(price));
        return http.postForObject(listingsUrl, form, ListingResponse.class);
    }
}
