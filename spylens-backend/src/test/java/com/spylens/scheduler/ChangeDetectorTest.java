package com.spylens.scheduler;

import com.spylens.entity.PriceSnapshot;
import com.spylens.entity.Product;
import com.spylens.entity.ProductEvent;
import com.spylens.entity.Store;
import com.spylens.repository.ProductEventRepository;
import com.spylens.repository.ProductRepository;
import com.spylens.repository.StoreRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ChangeDetectorTest {

    @Autowired ChangeDetector         detector;
    @Autowired ProductEventRepository eventRepo;
    @Autowired ProductRepository      productRepo;
    @Autowired StoreRepository        storeRepo;

    private Product product;

    @BeforeEach
    void setUp() {
        Store store = storeRepo.save(new Store("det-test.com", Store.Platform.GENERIC));
        product = productRepo.save(new Product(store, "Chaise", "https://det-test.com/p/chaise"));
    }

    private PriceSnapshot snap(double price, Boolean inStock) {
        return new PriceSnapshot(product, BigDecimal.valueOf(price), "EUR", inStock);
    }

    @Test
    void detects_new_product_on_first_scan() {
        List<ProductEvent> events = detector.detect(product, null, snap(100.0, true));
        assertThat(events).hasSize(1);
        assertThat(events.get(0).getType()).isEqualTo(ProductEvent.EventType.NEW_PRODUCT);
    }

    @Test
    void detects_price_drop() {
        List<ProductEvent> events = detector.detect(product, snap(100.0, true), snap(80.0, true));
        assertThat(events).hasSize(1);
        assertThat(events.get(0).getType()).isEqualTo(ProductEvent.EventType.PRICE_DROP);
        assertThat(events.get(0).getOldValue()).isEqualByComparingTo("100.0");
        assertThat(events.get(0).getNewValue()).isEqualByComparingTo("80.0");
    }

    @Test
    void detects_price_rise() {
        List<ProductEvent> events = detector.detect(product, snap(80.0, true), snap(100.0, true));
        assertThat(events).hasSize(1);
        assertThat(events.get(0).getType()).isEqualTo(ProductEvent.EventType.PRICE_RISE);
    }

    @Test
    void detects_out_of_stock() {
        List<ProductEvent> events = detector.detect(product, snap(80.0, true), snap(80.0, false));
        assertThat(events).hasSize(1);
        assertThat(events.get(0).getType()).isEqualTo(ProductEvent.EventType.OUT_OF_STOCK);
    }

    @Test
    void detects_back_in_stock() {
        List<ProductEvent> events = detector.detect(product, snap(80.0, false), snap(80.0, true));
        assertThat(events).hasSize(1);
        assertThat(events.get(0).getType()).isEqualTo(ProductEvent.EventType.BACK_IN_STOCK);
    }

    @Test
    void detects_price_drop_and_stock_change_together() {
        List<ProductEvent> events = detector.detect(product, snap(100.0, true), snap(70.0, false));
        assertThat(events).hasSize(2);
        assertThat(events).extracting(ProductEvent::getType)
                .containsExactlyInAnyOrder(
                        ProductEvent.EventType.PRICE_DROP,
                        ProductEvent.EventType.OUT_OF_STOCK);
    }

    @Test
    void no_event_when_nothing_changes() {
        List<ProductEvent> events = detector.detect(product, snap(80.0, true), snap(80.0, true));
        assertThat(events).isEmpty();
    }

    @Test
    void events_are_persisted_in_database() {
        detector.detect(product, null, snap(100.0, true));
        detector.detect(product, snap(100.0, true), snap(85.0, true));
        List<ProductEvent> all = eventRepo.findByProductIdOrderByOccurredAtDesc(product.getId());
        assertThat(all).hasSize(2);
    }
}
