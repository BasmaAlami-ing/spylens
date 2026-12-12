package com.spylens.snapshot;

import com.spylens.entity.PriceSnapshot;
import com.spylens.repository.PriceSnapshotRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/products/{productId}/prices")
@Tag(name = "Price History", description = "Historique des prix d'un produit")
public class PriceHistoryController {

    private final PriceSnapshotRepository snapshotRepo;

    public PriceHistoryController(PriceSnapshotRepository snapshotRepo) {
        this.snapshotRepo = snapshotRepo;
    }

    public record PricePointDto(String date, double price, String currency, Boolean inStock) {}

    @GetMapping
    @Operation(summary = "Historique des prix d'un produit")
    public ResponseEntity<List<PricePointDto>> getHistory(@PathVariable Long productId) {
        List<PriceSnapshot> snapshots =
                snapshotRepo.findByProductIdOrderByCollectedAtDesc(productId);

        List<PricePointDto> points = snapshots.stream()
                .map(s -> new PricePointDto(
                        s.getCollectedAt().toString(),
                        s.getPrice().doubleValue(),
                        s.getCurrency(),
                        s.getInStock()))
                .toList();

        return ResponseEntity.ok(points);
    }
}
