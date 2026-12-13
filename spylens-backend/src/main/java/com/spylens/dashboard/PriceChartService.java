package com.spylens.dashboard;

import com.spylens.config.BadRequestException;
import com.spylens.config.ResourceNotFoundException;
import com.spylens.entity.PriceSnapshot;
import com.spylens.entity.Product;
import com.spylens.repository.PriceSnapshotRepository;
import com.spylens.repository.ProductRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * US27 — courbe de prix sur 7, 30 ou 90 jours.
 *
 * <p>Un relevé n'est enregistré que quand le prix change : pour que la courbe commence
 * au début de la période, on y place le dernier prix connu avant (point START), puis
 * les relevés de la période (SNAPSHOT), puis le dernier prix prolongé jusqu'à maintenant (NOW).
 * Une baisse = un relevé moins cher que le précédent (même règle que ChangeDetector, US15).
 */
@Service
public class PriceChartService {

    private final ProductRepository       productRepo;
    private final PriceSnapshotRepository snapshotRepo;
    private final Clock                   clock;

    @Autowired
    public PriceChartService(ProductRepository productRepo, PriceSnapshotRepository snapshotRepo) {
        this(productRepo, snapshotRepo, Clock.systemUTC());
    }

    PriceChartService(ProductRepository productRepo, PriceSnapshotRepository snapshotRepo, Clock clock) {
        this.productRepo  = productRepo;
        this.snapshotRepo = snapshotRepo;
        this.clock        = clock;
    }

    @Transactional(readOnly = true)
    public PriceChartDto chart(Long productId, int days) {
        if (days < 1 || days > 365) throw new BadRequestException("La période doit être comprise entre 1 et 365 jours.");
        Product product = productRepo.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Produit introuvable : " + productId));

        Instant now  = Instant.now(clock);
        Instant from = now.minus(days, ChronoUnit.DAYS);
        Optional<PriceSnapshot> before = snapshotRepo.findTopByProductIdAndCollectedAtLessThanOrderByCollectedAtDesc(productId, from);
        List<PriceSnapshot> inPeriod = snapshotRepo.findByProductIdAndCollectedAtGreaterThanEqualOrderByCollectedAtAsc(productId, from);

        List<PriceChartDto.Point> points = new ArrayList<>();
        before.ifPresent(s -> points.add(new PriceChartDto.Point(from.toString(), price(s), s.getInStock(), "START")));
        inPeriod.forEach(s -> points.add(new PriceChartDto.Point(s.getCollectedAt().toString(), price(s), s.getInStock(), "SNAPSHOT")));

        // Baisses : chaque relevé comparé au prix précédent (le prix de départ compte pour le premier)
        List<PriceChartDto.Drop> drops = new ArrayList<>();
        Double previous = before.map(PriceChartService::price).orElse(null);
        for (PriceSnapshot s : inPeriod) {
            double p = price(s);
            if (previous != null && p < previous) {
                drops.add(new PriceChartDto.Drop(s.getCollectedAt().toString(), previous, p, pct(previous, p), false));
            }
            previous = p;
        }
        if (!drops.isEmpty()) {
            PriceChartDto.Drop last = drops.remove(drops.size() - 1);
            drops.add(new PriceChartDto.Drop(last.date(), last.oldPrice(), last.newPrice(), last.pct(), true));
        }

        PriceChartDto.Stats stats = null;
        String currency = null;
        Optional<PriceSnapshot> latest = inPeriod.isEmpty() ? before : Optional.of(inPeriod.get(inPeriod.size() - 1));
        if (latest.isPresent()) {
            PriceSnapshot l = latest.get();
            currency = l.getCurrency();
            points.add(new PriceChartDto.Point(now.toString(), price(l), l.getInStock(), "NOW"));
            double first = points.get(0).price();
            double min = points.stream().mapToDouble(PriceChartDto.Point::price).min().orElse(first);
            double max = points.stream().mapToDouble(PriceChartDto.Point::price).max().orElse(first);
            stats = new PriceChartDto.Stats(price(l), min, max, pct(first, price(l)), drops.size());
        }

        return new PriceChartDto(product.getId(), product.getTitle(), product.getStore().getDomain(), product.getUrl(),
                product.getImage(),
                currency, days, from.toString(), now.toString(), before.map(PriceChartService::price).orElse(null),
                points, drops, stats);
    }

    private static double price(PriceSnapshot s) {
        return s.getPrice().doubleValue();
    }

    private static double pct(double from, double to) {
        return from == 0 ? 0 : Math.round((to - from) / from * 1000) / 10.0;
    }
}
