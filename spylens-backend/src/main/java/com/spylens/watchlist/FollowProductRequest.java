package com.spylens.watchlist;

import jakarta.validation.constraints.NotBlank;

public record FollowProductRequest(
        @NotBlank String url,
        String title,
        String image,
        Double price,
        String currency,
        Boolean inStock
) {}
