package com.spylens.watchlist;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/watchlist")
@Tag(name = "Watchlist", description = "Gestion de la liste de surveillance")
public class WatchlistController {

    private final WatchlistService watchlistService;

    public WatchlistController(WatchlistService watchlistService) {
        this.watchlistService = watchlistService;
    }

    @PostMapping
    @Operation(summary = "Suivre un produit")
    public ResponseEntity<WatchlistResponse> follow(
            @AuthenticationPrincipal UserDetails user,
            @Valid @RequestBody FollowProductRequest req) {
        WatchlistResponse resp = watchlistService.followProduct(user.getUsername(), req);
        HttpStatus status = resp.alreadyFollowed() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(resp);
    }

    @GetMapping
    @Operation(summary = "Liste des produits suivis")
    public ResponseEntity<List<WatchlistItemDto>> list(
            @AuthenticationPrincipal UserDetails user) {
        return ResponseEntity.ok(watchlistService.getWatchlist(user.getUsername()));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Arrêter le suivi d'un produit")
    public ResponseEntity<Void> unfollow(
            @AuthenticationPrincipal UserDetails user,
            @PathVariable Long id) {
        watchlistService.unfollow(user.getUsername(), id);
        return ResponseEntity.noContent().build();
    }
}
