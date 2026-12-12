package com.spylens.store;

import com.spylens.entity.Watchlist;
import io.swagger.v3.oas.annotations.media.Schema;

public record StoreDto(
        @Schema(example = "3")                        Long   id,
        @Schema(example = "allbirds.com")             String domain,
        @Schema(example = "https://allbirds.com")     String url,
        @Schema(example = "SHOPIFY")                  String platform,
        @Schema(example = "2026-12-12T20:15:30Z")     String addedAt
) {
    public static StoreDto from(Watchlist entry) {
        var s = entry.getStore();
        return new StoreDto(
                s.getId(),
                s.getDomain(),
                "https://" + s.getDomain(),
                s.getPlatform().name(),
                entry.getAddedAt().toString());
    }
}
