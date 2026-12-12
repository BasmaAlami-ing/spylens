package com.spylens.watchlist;

public record WatchlistItemDto(
        Long   watchlistId,
        Long   productId,
        String title,
        String url,
        String image,
        String addedAt,
        String storeDomain      // US27 : affiché dans le sélecteur de produit du dashboard
) {}
