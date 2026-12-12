package com.spylens.alert;

import com.spylens.auth.User;
import com.spylens.auth.UserRepository;
import com.spylens.config.BadRequestException;
import com.spylens.entity.AlertNotification;
import com.spylens.entity.ProductEvent;
import com.spylens.repository.AlertNotificationRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;

/** US29 — historique des alertes déclenchées de l'utilisateur connecté. */
@Service
public class AlertHistoryService {

    private final AlertNotificationRepository notificationRepo;
    private final UserRepository              userRepo;

    public AlertHistoryService(AlertNotificationRepository notificationRepo, UserRepository userRepo) {
        this.notificationRepo = notificationRepo;
        this.userRepo         = userRepo;
    }

    @Transactional(readOnly = true)
    public AlertHistoryDto history(String email, Long productId, ProductEvent.EventType type, int page, int size) {
        if (page < 0) throw new BadRequestException("La page doit être positive.");
        if (size < 1 || size > 200) throw new BadRequestException("La taille de page doit être comprise entre 1 et 200.");
        User user = userRepo.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("Utilisateur introuvable"));

        Page<AlertNotification> result = notificationRepo.history(user.getId(), productId, type, PageRequest.of(page, size));

        List<AlertHistoryDto.ProductOption> products = notificationRepo.productsInHistory(user.getId()).stream()
                .map(r -> new AlertHistoryDto.ProductOption((Long) r[0], (String) r[1], (String) r[2]))
                .sorted(Comparator.comparing(AlertHistoryDto.ProductOption::title, String.CASE_INSENSITIVE_ORDER))
                .toList();
        List<String> types = notificationRepo.typesInHistory(user.getId()).stream()
                .map(Enum::name).sorted().toList();

        return new AlertHistoryDto(
                result.getContent().stream().map(AlertHistoryService::toItem).toList(),
                result.getTotalElements(), page, size, products, types);
    }

    private static AlertHistoryDto.Item toItem(AlertNotification n) {
        Double oldPrice = n.getOldValue() == null ? null : n.getOldValue().doubleValue();
        Double newPrice = n.getNewValue() == null ? null : n.getNewValue().doubleValue();
        return new AlertHistoryDto.Item(
                n.getId(), n.getTriggeredAt().toString(),
                n.getProduct().getId(), n.getProduct().getTitle(), n.getProduct().getStore().getDomain(),
                n.getType().name(), n.getChannel().name(), n.isDelivered(),
                oldPrice, newPrice, changePct(n.getOldValue(), n.getNewValue()), n.getCurrency(), n.getAlertId());
    }

    private static Double changePct(BigDecimal oldValue, BigDecimal newValue) {
        if (oldValue == null || newValue == null || oldValue.signum() == 0) return null;
        double pct = (newValue.doubleValue() - oldValue.doubleValue()) / oldValue.doubleValue() * 100;
        return Math.round(pct * 10) / 10.0;
    }
}
