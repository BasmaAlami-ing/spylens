package com.spylens.scheduler;

import com.spylens.entity.ProductEvent;
import com.spylens.repository.ProductEventRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Tag(name = "Events", description = "Journal des changements détectés")
public class EventController {

    private final ProductEventRepository eventRepo;

    public EventController(ProductEventRepository eventRepo) {
        this.eventRepo = eventRepo;
    }

    public record EventDto(
            Long id, Long productId, String productTitle,
            String type, Double oldValue, Double newValue, String occurredAt) {}

    @GetMapping("/events")
    @Operation(summary = "50 derniers événements (tous produits)")
    public ResponseEntity<List<EventDto>> recent() {
        return ResponseEntity.ok(toDto(eventRepo.findTop50ByOrderByOccurredAtDesc()));
    }

    @GetMapping("/products/{productId}/events")
    @Operation(summary = "Événements d'un produit")
    public ResponseEntity<List<EventDto>> byProduct(@PathVariable Long productId) {
        return ResponseEntity.ok(
                toDto(eventRepo.findByProductIdOrderByOccurredAtDesc(productId)));
    }

    private List<EventDto> toDto(List<ProductEvent> events) {
        return events.stream().map(e -> new EventDto(
                e.getId(),
                e.getProduct().getId(),
                e.getProduct().getTitle(),
                e.getType().name(),
                e.getOldValue() != null ? e.getOldValue().doubleValue() : null,
                e.getNewValue() != null ? e.getNewValue().doubleValue() : null,
                e.getOccurredAt().toString()
        )).toList();
    }
}
