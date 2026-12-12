package com.spylens.forecast;

import com.spylens.config.ResourceNotFoundException;
import com.spylens.entity.PriceSnapshot;
import com.spylens.repository.PriceSnapshotRepository;
import com.spylens.repository.ProductRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/** US24 — envoie l'historique du produit au service Python et met en forme la prévision. */
@Service
public class ForecastService {

    public static final int HORIZON = 7;
    /** En dessous de ±1 % sur l'horizon, la tendance est « stable ». */
    private static final double TREND_THRESHOLD_PCT = 1.0;

    private final ProductRepository       productRepo;
    private final PriceSnapshotRepository snapshotRepo;
    private final MlClient                mlClient;
    private final Clock                   clock;

    @Autowired
    public ForecastService(ProductRepository productRepo,
                           PriceSnapshotRepository snapshotRepo,
                           MlClient mlClient) {
        this(productRepo, snapshotRepo, mlClient, Clock.systemUTC());
    }

    ForecastService(ProductRepository productRepo, PriceSnapshotRepository snapshotRepo,
                    MlClient mlClient, Clock clock) {
        this.productRepo  = productRepo;
        this.snapshotRepo = snapshotRepo;
        this.mlClient     = mlClient;
        this.clock        = clock;
    }

    /** Relevés du produit, du plus ancien au plus récent (404 si produit inconnu ou sans relevé). */
    private List<PriceSnapshot> snapshots(Long productId) {
        if (!productRepo.existsById(productId)) {
            throw new ResourceNotFoundException("Produit introuvable : " + productId);
        }
        List<PriceSnapshot> snaps = snapshotRepo.findByProductIdOrderByCollectedAtAsc(productId);
        if (snaps.isEmpty()) {
            throw new ResourceNotFoundException("Aucun relevé de prix pour ce produit : impossible de prévoir.");
        }
        return snaps;
    }

    private static List<MlClient.HistoryPoint> history(List<PriceSnapshot> snaps) {
        return snaps.stream()
                .map(s -> new MlClient.HistoryPoint(s.getCollectedAt().toString(), s.getPrice().doubleValue()))
                .toList();
    }

    /** La série est prolongée jusqu'à aujourd'hui (dernier prix reporté) : la prévision part de demain. */
    private String today() {
        return LocalDate.now(clock).toString();
    }

    // ── US25 : probabilité de baisse ─────────────────────────────────────
    @Transactional(readOnly = true)
    public DropProbabilityDto dropProbability(Long productId) {
        MlClient.PythonDrop d = mlClient.dropProbability(history(snapshots(productId)), today());
        return new DropProbabilityDto(
                productId, d.probability(), d.level(), d.horizonDays(), d.dropThresholdPct(),
                d.historyDays(), d.reason(), d.modelTrainedAt(),
                d.reasons().stream()
                        .map(r -> new DropProbabilityDto.Reason(r.feature(), r.text(), r.effect()))
                        .toList());
    }

    // ── US24 : prévision du prix ─────────────────────────────────────────
    @Transactional(readOnly = true)
    public ForecastDto forecast(Long productId) {
        List<PriceSnapshot> snaps = snapshots(productId);
        MlClient.PythonForecast f = mlClient.forecast(history(snaps), HORIZON, today());

        double last = f.lastPrice();
        double end  = f.points().isEmpty() ? last : f.points().get(f.points().size() - 1).price();
        double change = last == 0 ? 0 : Math.round((end - last) / last * 1000) / 10.0;
        String trend = change < -TREND_THRESHOLD_PCT ? "BAISSE" : change > TREND_THRESHOLD_PCT ? "HAUSSE" : "STABLE";

        return new ForecastDto(
                productId,
                snaps.get(snaps.size() - 1).getCurrency(),
                f.method(), f.horizon(), last, f.lastDate(), f.naive(), f.historyDays(), f.reason(),
                change, trend,
                f.points().stream()
                        .map(p -> new ForecastDto.Point(p.date(), p.price(), p.lower(), p.upper()))
                        .toList());
    }
}
