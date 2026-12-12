package com.spylens.alert;

import com.spylens.auth.User;
import com.spylens.auth.UserRepository;
import com.spylens.entity.Alert;
import com.spylens.entity.Product;
import com.spylens.repository.AlertRepository;
import com.spylens.repository.ProductRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AlertService {

    private final AlertRepository   alertRepo;
    private final ProductRepository productRepo;
    private final UserRepository    userRepo;

    public AlertService(AlertRepository alertRepo,
                        ProductRepository productRepo,
                        UserRepository userRepo) {
        this.alertRepo   = alertRepo;
        this.productRepo = productRepo;
        this.userRepo    = userRepo;
    }

    // ── Créer une alerte ──────────────────────────────────────────────────
    @Transactional
    public AlertDto create(String email, CreateAlertRequest req) {
        User user = findUser(email);
        Product product = productRepo.findById(req.productId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Produit introuvable : " + req.productId()));

        Alert alert = new Alert(user, product, req.type(), req.threshold(), req.channel());
        return AlertDto.from(alertRepo.save(alert));
    }

    // ── Lister les alertes de l'utilisateur ──────────────────────────────
    @Transactional(readOnly = true)
    public List<AlertDto> list(String email) {
        User user = findUser(email);
        return alertRepo.findByUserId(user.getId()).stream()
                .map(AlertDto::from)
                .toList();
    }

    // ── Activer / désactiver ──────────────────────────────────────────────
    @Transactional
    public AlertDto toggle(String email, Long alertId, boolean active) {
        Alert alert = findAlertForUser(email, alertId);
        alert.setActive(active);
        return AlertDto.from(alertRepo.save(alert));
    }

    // ── Supprimer ─────────────────────────────────────────────────────────
    @Transactional
    public void delete(String email, Long alertId) {
        Alert alert = findAlertForUser(email, alertId);
        alertRepo.delete(alert);
    }

    // ── Helpers ───────────────────────────────────────────────────────────
    private User findUser(String email) {
        return userRepo.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("Utilisateur introuvable"));
    }

    private Alert findAlertForUser(String email, Long alertId) {
        User user = findUser(email);
        Alert alert = alertRepo.findById(alertId)
                .orElseThrow(() -> new IllegalArgumentException("Alerte introuvable : " + alertId));
        if (!alert.getUser().getId().equals(user.getId()))
            throw new IllegalArgumentException("Non autorisé");
        return alert;
    }
}
