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
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * US26 — indicateurs calculés par des requêtes de comptage en base (rapides et
 * toujours cohérents avec les données), limités à l'utilisateur connecté.
 */
@Service
public class DashboardService {

    private static final ZoneId PARIS = ZoneId.of("Europe/Paris");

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
        // La période compte des jours entiers (aujourd'hui compris, heure de Paris) : les indicateurs et la
        // courbe jour par jour portent ainsi exactement sur les mêmes changements
        LocalDate today = LocalDate.now(PARIS);
        LocalDate firstDay = today.minusDays(days - 1);
        Instant since = firstDay.atStartOfDay(PARIS).toInstant();
        Instant previousSince = firstDay.minusDays(days).atStartOfDay(PARIS).toInstant();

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
                        e.getProduct().getImage(),
                        e.getType().name(),
                        e.getOldValue() == null ? null : e.getOldValue().doubleValue(),
                        e.getNewValue() == null ? null : e.getNewValue().doubleValue(),
                        e.getOccurredAt().toString()))
                .toList();

        // Activité jour par jour (heure de Paris) et comparaison avec la période précédente
        ProductEvent.EventType excluded = ProductEvent.EventType.PRICE_ANOMALY;
        Map<LocalDate, Long> perDay = new LinkedHashMap<>();
        for (int i = days - 1; i >= 0; i--) perDay.put(today.minusDays(i), 0L);
        for (Instant t : eventRepo.changeTimesForUser(user.getId(), since, excluded)) {
            perDay.computeIfPresent(t.atZone(PARIS).toLocalDate(), (d, n) -> n + 1);
        }
        List<DashboardSummaryDto.DayCount> activity = perDay.entrySet().stream()
                .map(e -> new DashboardSummaryDto.DayCount(e.getKey().toString(), e.getValue()))
                .toList();
        long previous = eventRepo.countChangesForUser(user.getId(), previousSince, since, excluded);
        long added = watchlistRepo.countByUserIdAndProductIsNotNullAndAddedAtGreaterThanEqual(user.getId(), since);

        return new DashboardSummaryDto(
                days,
                watchlistRepo.countByUserIdAndProductIsNotNull(user.getId()),
                changes,
                byType,
                alertRepo.countByUserIdAndActiveTrue(user.getId()),
                watchlistRepo.countByUserIdAndStoreIsNotNullAndProductIsNull(user.getId()),
                recent,
                previous,
                added,
                activity,
                now.toString());
    }
}
