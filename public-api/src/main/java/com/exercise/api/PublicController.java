package com.exercise.api;

import jakarta.validation.Valid;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClientException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/public-api")
@Validated
public class PublicController {
    private final PropertyClient client;

    PublicController(PropertyClient client) {
        this.client = client;
    }

    record NewUser(@NotBlank String name) {}
    record NewListing(@NotNull @Positive Integer userId, @NotBlank @Pattern(regexp = "rent|sale") String listingType,
                      @NotNull @Positive Integer price) {}
    record PublicListing(int id, String listingType, int price, long createdAt, long updatedAt,
                         PropertyClient.User user) {}
    record ListingsResponse(boolean result, List<PublicListing> listings) {}

    @PostMapping(value = "/users", consumes = MediaType.APPLICATION_JSON_VALUE)
    PropertyClient.UserResponse createUser(@Valid @RequestBody NewUser request) {
        return client.createUser(request.name());
    }

    @PostMapping(value = "/listings", consumes = MediaType.APPLICATION_JSON_VALUE)
    PropertyClient.ListingResponse createListing(@Valid @RequestBody NewListing request) {
        return client.createListing(request.userId(), request.listingType(), request.price());
    }

    @GetMapping("/listings")
    ListingsResponse listings(@RequestParam(defaultValue = "1") @Min(1) int pageNum,
                              @RequestParam(defaultValue = "10") @Min(1) int pageSize,
                              @RequestParam(required = false) @Min(1) Integer userId) {
        var owners = new HashMap<Integer, PropertyClient.User>();
        var listings = client.listings(pageNum, pageSize, userId).stream().map(listing -> {
            var owner = owners.computeIfAbsent(listing.userId(), client::user);
            return new PublicListing(listing.id(), listing.listingType(), listing.price(),
                    listing.createdAt(), listing.updatedAt(), owner);
        }).toList();
        return new ListingsResponse(true, listings);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Map<String, Object> invalidInput(ConstraintViolationException error) {
        return Map.of("result", false, "message", error.getMessage());
    }

    @ExceptionHandler(RestClientException.class)
    @ResponseStatus(HttpStatus.BAD_GATEWAY)
    Map<String, Object> upstreamFailure() {
        return Map.of("result", false, "message", "Could not retrieve a valid response from an internal service");
    }
}
