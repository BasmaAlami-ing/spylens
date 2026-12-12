package com.spylens.notification;

import com.spylens.auth.User;
import com.spylens.auth.UserRepository;
import com.spylens.entity.Alert;
import com.spylens.entity.Product;
import com.spylens.entity.ProductEvent;
import com.spylens.entity.Store;
import com.spylens.repository.AlertRepository;
import com.spylens.repository.ProductRepository;
import com.spylens.repository.StoreRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

/**
 * US19 — une alerte désactivée n'envoie plus rien ; une alerte active envoie.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class AlertDispatcherTest {

    @Autowired AlertDispatcher   dispatcher;
    @Autowired AlertRepository   alertRepo;
    @Autowired ProductRepository productRepo;
    @Autowired StoreRepository   storeRepo;
    @Autowired UserRepository    userRepo;

    @MockBean EmailNotifier emailNotifier;

    private User    user;
    private Product product;

    @BeforeEach
    void setUp() {
        String domain = "dispatch-test-" + System.nanoTime() + ".com";
        Store store = storeRepo.save(new Store(domain, Store.Platform.GENERIC));
        product = productRepo.save(new Product(store, "Lampe", "https://" + domain + "/p/lampe"));
        user    = userRepo.save(new User("dispatch_" + System.nanoTime() + "@example.com", "password-hash"));
    }

    private Alert saveAlert(boolean active) {
        Alert a = new Alert(user, product, Alert.AlertType.PRICE_DROP,
                BigDecimal.valueOf(5), Alert.Channel.EMAIL);
        a.setActive(active);
        return alertRepo.save(a);
    }

    private ProductEvent priceDrop() {
        return new ProductEvent(product, ProductEvent.EventType.PRICE_DROP,
                BigDecimal.valueOf(100), BigDecimal.valueOf(80));
    }

    @Test
    void active_alert_sends_email() {
        Alert alert = saveAlert(true);

        dispatcher.dispatch(priceDrop());

        verify(emailNotifier, times(1))
                .send(argThat(a -> a.getId().equals(alert.getId())), any());
    }

    @Test
    void disabled_alert_sends_nothing() {
        saveAlert(false);

        dispatcher.dispatch(priceDrop());

        verify(emailNotifier, never()).send(any(), any());
    }

    @Test
    void only_active_alerts_are_notified() {
        Alert active = saveAlert(true);
        saveAlert(false);

        dispatcher.dispatch(priceDrop());

        verify(emailNotifier, times(1)).send(any(), any());
        verify(emailNotifier).send(argThat(a -> a.getId().equals(active.getId())), any());
    }

    @Test
    void reactivated_alert_sends_again() {
        Alert alert = saveAlert(false);
        dispatcher.dispatch(priceDrop());
        verify(emailNotifier, never()).send(any(), any());

        alert.setActive(true);
        alertRepo.save(alert);
        dispatcher.dispatch(priceDrop());

        verify(emailNotifier, times(1)).send(any(), any());
    }
}
