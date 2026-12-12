package com.spylens.watchlist;

public record WatchlistResponse(
        Long   productId,
        String title,
        boolean alreadyFollowed,
        String message
) {}
