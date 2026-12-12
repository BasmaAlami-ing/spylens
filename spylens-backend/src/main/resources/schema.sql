-- SpyLens – script de création du schéma MySQL (référence documentaire)
-- Hibernate génère les tables automatiquement via ddl-auto=update.
-- Ce fichier sert de documentation et peut être joué sur une base vierge.

CREATE TABLE IF NOT EXISTS users (
    id       BIGINT       NOT NULL AUTO_INCREMENT,
    email    VARCHAR(255) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS stores (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    domain          VARCHAR(255) NOT NULL UNIQUE,
    platform        VARCHAR(20)  NOT NULL DEFAULT 'GENERIC',
    last_scanned_at DATETIME,
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS products (
    id       BIGINT        NOT NULL AUTO_INCREMENT,
    store_id BIGINT        NOT NULL,
    title    VARCHAR(512)  NOT NULL,
    url      VARCHAR(2048) NOT NULL,
    image    VARCHAR(2048),
    category VARCHAR(255),
    PRIMARY KEY (id),
    CONSTRAINT fk_product_store FOREIGN KEY (store_id) REFERENCES stores (id)
);

CREATE TABLE IF NOT EXISTS price_snapshots (
    id           BIGINT         NOT NULL AUTO_INCREMENT,
    product_id   BIGINT         NOT NULL,
    price        DECIMAL(12, 2) NOT NULL,
    currency     VARCHAR(3),
    in_stock     BOOLEAN,
    collected_at DATETIME       NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_snapshot_product FOREIGN KEY (product_id) REFERENCES products (id)
);

-- US15 : journal des changements détectés (old_value / new_value : prix avant / après ;
-- pour PRICE_ANOMALY, old_value = prix habituel, US23)
CREATE TABLE IF NOT EXISTS events (
    id          BIGINT         NOT NULL AUTO_INCREMENT,
    product_id  BIGINT         NOT NULL,
    type        VARCHAR(30)    NOT NULL,
    old_value   DECIMAL(12, 2),
    new_value   DECIMAL(12, 2),
    occurred_at DATETIME       NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_event_product FOREIGN KEY (product_id) REFERENCES products (id)
);

-- Une ligne = un produit suivi (product_id renseigné)
--          ou une boutique concurrente suivie (store_id seul, US20).
CREATE TABLE IF NOT EXISTS watchlists (
    id         BIGINT   NOT NULL AUTO_INCREMENT,
    user_id    BIGINT   NOT NULL,
    product_id BIGINT,
    store_id   BIGINT,
    added_at   DATETIME NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_watchlist_user    FOREIGN KEY (user_id)    REFERENCES users    (id),
    CONSTRAINT fk_watchlist_product FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT fk_watchlist_store   FOREIGN KEY (store_id)   REFERENCES stores   (id),
    CONSTRAINT uq_watchlist         UNIQUE (user_id, product_id, store_id)
);

CREATE TABLE IF NOT EXISTS alerts (
    id         BIGINT         NOT NULL AUTO_INCREMENT,
    user_id    BIGINT         NOT NULL,
    product_id BIGINT         NOT NULL,
    type       VARCHAR(30)    NOT NULL,
    threshold  DECIMAL(10, 2),
    channel    VARCHAR(10)    NOT NULL,
    active     BOOLEAN        NOT NULL DEFAULT TRUE,
    created_at DATETIME       NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_alert_user    FOREIGN KEY (user_id)    REFERENCES users    (id),
    CONSTRAINT fk_alert_product FOREIGN KEY (product_id) REFERENCES products (id)
);

-- US22 : corrections manuelles d'appariement (paire rangée : product_a_id < product_b_id)
CREATE TABLE IF NOT EXISTS product_matches (
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    user_id      BIGINT      NOT NULL,
    product_a_id BIGINT      NOT NULL,
    product_b_id BIGINT      NOT NULL,
    status       VARCHAR(10) NOT NULL,          -- CONFIRMED | REJECTED
    created_at   DATETIME    NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_match_user      FOREIGN KEY (user_id)      REFERENCES users    (id),
    CONSTRAINT fk_match_product_a FOREIGN KEY (product_a_id) REFERENCES products (id),
    CONSTRAINT fk_match_product_b FOREIGN KEY (product_b_id) REFERENCES products (id),
    CONSTRAINT uq_product_match   UNIQUE (user_id, product_a_id, product_b_id)
);

-- US29 : historique des alertes déclenchées.
-- alert_id sans clé étrangère (l'historique survit à la suppression d'une alerte) ;
-- une seule notification par alerte et par changement (uq_notification).
CREATE TABLE IF NOT EXISTS alert_notifications (
    id           BIGINT         NOT NULL AUTO_INCREMENT,
    user_id      BIGINT         NOT NULL,
    alert_id     BIGINT,
    product_id   BIGINT         NOT NULL,
    event_id     BIGINT,
    type         VARCHAR(30)    NOT NULL,
    channel      VARCHAR(10)    NOT NULL,
    delivered    BOOLEAN        NOT NULL,
    old_value    DECIMAL(12, 2),
    new_value    DECIMAL(12, 2),
    currency     VARCHAR(3),
    triggered_at DATETIME       NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_notification_user    FOREIGN KEY (user_id)    REFERENCES users    (id),
    CONSTRAINT fk_notification_product FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT fk_notification_event   FOREIGN KEY (event_id)   REFERENCES events   (id),
    CONSTRAINT uq_notification         UNIQUE (alert_id, event_id)
);
-- Index (user_id, triggered_at) : déclaré sur l'entité (@Index), créé par Hibernate.
