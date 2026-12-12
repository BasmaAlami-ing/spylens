package com.spylens.dashboard;

import com.spylens.auth.User;
import com.spylens.auth.UserRepository;
import com.spylens.config.BadRequestException;
import com.spylens.entity.ProductEvent;
import com.spylens.repository.AlertRepository;
import com.spylens.repository.ProductEventRepository;
import com.spylens.repository.WatchlistRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * US26 — indicateurs calculés par des requêtes de comptage en base (rapides et
 * toujours cohérents avec les données), limités à l'utilisateur connecté.
 */
@Service
public class DashboardService {

    private final UserRepository         userRepo;
    private final WatchlistRepository    watchlistRepo;
    private final AlertRepository        alertRepo;
    private final ProductEventRepository eventRepo;

    public DashboardService(UserRepository userRepo, WatchlistRepository watchlistRepo,
                            AlertRepository alertRepo, ProductEventRepository eventRepo) {
        this.userRepo      = userRepo;
        this.watchlistRepo = watchlistRepo;
        this.alertRepo     = alertRepo;
        this.eventRepo     = eventRepo;
    }

    @Transactional(readOnly = true)
    public DashboardSummaryDto summary(String email, int days) {
        if (days < 1 || days > 365) throw new BadRequestException("La période doit être comprise entre 1 et 365 jours.");
        User user = userRepo.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("Utilisateur introuvable"));
        Instant now = Instant.now();
        Instant since = now.minus(days, ChronoUnit.DAYS);

        Map<String, Long> byType = new LinkedHashMap<>();
        for (Object[] row : eventRepo.countByTypeForUser(user.getId(), since)) {
            byType.put(((ProductEvent.EventType) row[0]).name(), (Long) row[1]);
        }
        long changes = byType.entrySet().stream()
                .filter(e -> !ProductEvent.EventType.PRICE_ANOMALY.name().equals(e.getKey()))
                .mapToLong(Map.Entry::getValue)
                .sum();

        List<DashboardSummaryDto.RecentChange> recent = eventRepo
                .recentForUser(user.getId(), since, PageRequest.of(0, 10)).stream()
                .map(e -> new DashboardSummaryDto.RecentChange(
                        e.getProduct().getId(), e.getProduct().getTitle(), e.getProduct().getStore().getDomain(),
                        e.getType().name(),
                        e.getOldValue() == null ? null : e.getOldValue().doubleValue(),
                        e.getNewValue() == null ? null : e.getNewValue().doubleValue(),
                        e.getOccurredAt().toString()))
                .toList();

        return new DashboardSummaryDto(
                days,
                watchlistRepo.countByUserIdAndProductIsNotNull(user.getId()),
                changes,
                byType,
                alertRepo.countByUserIdAndActiveTrue(user.getId()),
                watchlistRepo.countByUserIdAndStoreIsNotNullAndProductIsNull(user.getId()),
                recent,
                now.toString());
    }
}
