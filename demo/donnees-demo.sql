-- SpyLens — jeu de données de démonstration (US33)
-- FICHIER GÉNÉRÉ par demo/generer_demo.py : ne pas modifier à la main.
-- Chargement : demo/charger-demo.ps1 (Windows) ou demo/charger-demo.sh (Linux, macOS).
-- Relançable : seules les données de démonstration précédentes sont remplacées.
-- Compte : @demo_email (défini par le script de chargement), sinon demo@spylens.test / spylens-demo

SET NAMES utf8mb4;
START TRANSACTION;

-- ── 1. Compte qui reçoit la démonstration ─────────────────────────────────
SET @demo_email := IFNULL(@demo_email, 'demo@spylens.test');
-- Le compte de démonstration est créé s'il n'existe pas ; un autre compte doit déjà exister
INSERT IGNORE INTO users (email, password) SELECT 'demo@spylens.test', '$2a$10$9Qf1sLNBvHfNSfM4U/Ls4ORSezPXmmL2BOt04t.jZzWspXN1GhAkC' FROM DUAL WHERE @demo_email = 'demo@spylens.test';
SET @demo_user := (SELECT id FROM users WHERE email = @demo_email);
-- Compte introuvable : erreur explicite, rien n'est modifié
DROP TEMPORARY TABLE IF EXISTS demo_verification;
CREATE TEMPORARY TABLE demo_verification (compte_introuvable_creez_le_d_abord BIGINT NOT NULL);
INSERT INTO demo_verification VALUES (@demo_user);
DROP TEMPORARY TABLE demo_verification;

-- ── 2. Supprimer la démonstration précédente (le compte et ses vrais produits restent) ──
DROP TEMPORARY TABLE IF EXISTS demo_products;
CREATE TEMPORARY TABLE demo_products AS
  SELECT p.id FROM products p JOIN stores s ON s.id = p.store_id
  WHERE s.domain IN ('techmarket.example', 'electroplus.example', 'numeriko.example') OR p.url LIKE 'http://localhost:5173/demo/%';
DELETE FROM alert_notifications WHERE product_id IN (SELECT id FROM demo_products);
DELETE FROM alerts WHERE product_id IN (SELECT id FROM demo_products);
DELETE FROM product_matches WHERE product_a_id IN (SELECT id FROM demo_products);
DELETE FROM product_matches WHERE product_b_id IN (SELECT id FROM demo_products);
DELETE FROM watchlists WHERE product_id IN (SELECT id FROM demo_products);
DELETE w FROM watchlists w JOIN stores s ON s.id = w.store_id WHERE s.domain IN ('techmarket.example', 'electroplus.example', 'numeriko.example');
DELETE FROM events WHERE product_id IN (SELECT id FROM demo_products);
DELETE FROM price_snapshots WHERE product_id IN (SELECT id FROM demo_products);
DELETE FROM products WHERE id IN (SELECT id FROM demo_products);
DELETE FROM stores WHERE domain IN ('techmarket.example', 'electroplus.example', 'numeriko.example');
DROP TEMPORARY TABLE demo_products;

-- ── 3. Boutiques concurrentes (fictives), suivies par le compte ────────────
INSERT INTO stores (domain, platform, last_scanned_at) VALUES ('techmarket.example', 'GENERIC', UTC_TIMESTAMP() - INTERVAL 30 MINUTE);
SET @s_techmarket := LAST_INSERT_ID();
INSERT INTO watchlists (user_id, product_id, store_id, added_at) VALUES (@demo_user, NULL, @s_techmarket, UTC_TIMESTAMP() - INTERVAL 129600 MINUTE);
INSERT INTO stores (domain, platform, last_scanned_at) VALUES ('electroplus.example', 'SHOPIFY', UTC_TIMESTAMP() - INTERVAL 30 MINUTE);
SET @s_electroplus := LAST_INSERT_ID();
INSERT INTO watchlists (user_id, product_id, store_id, added_at) VALUES (@demo_user, NULL, @s_electroplus, UTC_TIMESTAMP() - INTERVAL 129600 MINUTE);
INSERT INTO stores (domain, platform, last_scanned_at) VALUES ('numeriko.example', 'GENERIC', UTC_TIMESTAMP() - INTERVAL 30 MINUTE);
SET @s_numeriko := LAST_INSERT_ID();
INSERT INTO watchlists (user_id, product_id, store_id, added_at) VALUES (@demo_user, NULL, @s_numeriko, UTC_TIMESTAMP() - INTERVAL 129600 MINUTE);

-- ── 4. Produits, relevés de prix et changements détectés ──────────────────
-- Casque Sony WH-1000XM5 Noir (TechMarket)
INSERT INTO products (store_id, title, url, image, category) VALUES (@s_techmarket, 'Casque Sony WH-1000XM5 Noir', 'http://localhost:5173/demo/techmarket/casque-sony-wh-1000xm5.html', 'http://localhost:5173/demo/img/sony.svg', 'Audio');
SET @p_tm_sony := LAST_INSERT_ID();
INSERT INTO watchlists (user_id, product_id, store_id, added_at) VALUES (@demo_user, @p_tm_sony, NULL, UTC_TIMESTAMP() - INTERVAL 128237 MINUTE);
INSERT INTO price_snapshots (product_id, price, currency, in_stock, collected_at) VALUES
  (@p_tm_sony, 379.99, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 128237 MINUTE),
  (@p_tm_sony, 369.99, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 102443 MINUTE),
  (@p_tm_sony, 359.99, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 83554 MINUTE),
  (@p_tm_sony, 349.99, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 63572 MINUTE),
  (@p_tm_sony, 339.99, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 44683 MINUTE),
  (@p_tm_sony, 299.99, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 30513 MINUTE),
  (@p_tm_sony, 339.99, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 24701 MINUTE),
  (@p_tm_sony, 329.99, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 13077 MINUTE),
  (@p_tm_sony, 319.99, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 4359 MINUTE);
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_sony, 'NEW_PRODUCT', NULL, 379.99, UTC_TIMESTAMP() - INTERVAL 128237 MINUTE);
SET @e1 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_sony, 'PRICE_DROP', 379.99, 369.99, UTC_TIMESTAMP() - INTERVAL 102443 MINUTE);
SET @e2 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_sony, 'PRICE_DROP', 369.99, 359.99, UTC_TIMESTAMP() - INTERVAL 83554 MINUTE);
SET @e3 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_sony, 'PRICE_DROP', 359.99, 349.99, UTC_TIMESTAMP() - INTERVAL 63572 MINUTE);
SET @e4 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_sony, 'PRICE_DROP', 349.99, 339.99, UTC_TIMESTAMP() - INTERVAL 44683 MINUTE);
SET @e5 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_sony, 'PRICE_DROP', 339.99, 299.99, UTC_TIMESTAMP() - INTERVAL 30513 MINUTE);
SET @e6 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_sony, 'PRICE_ANOMALY', 359.99, 299.99, UTC_TIMESTAMP() - INTERVAL 30513 MINUTE);
SET @e7 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_sony, 'PRICE_RISE', 299.99, 339.99, UTC_TIMESTAMP() - INTERVAL 24701 MINUTE);
SET @e8 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_sony, 'PRICE_DROP', 339.99, 329.99, UTC_TIMESTAMP() - INTERVAL 13077 MINUTE);
SET @e9 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_sony, 'PRICE_DROP', 329.99, 319.99, UTC_TIMESTAMP() - INTERVAL 4359 MINUTE);
SET @e10 := LAST_INSERT_ID();

-- Sony WH-1000XM5 Casque sans fil Noir (ElectroPlus)
INSERT INTO products (store_id, title, url, image, category) VALUES (@s_electroplus, 'Sony WH-1000XM5 Casque sans fil Noir', 'http://localhost:5173/demo/electroplus/sony-wh-1000xm5-noir.html', 'http://localhost:5173/demo/img/sony.svg', 'Audio');
SET @p_ep_sony := LAST_INSERT_ID();
INSERT INTO watchlists (user_id, product_id, store_id, added_at) VALUES (@demo_user, @p_ep_sony, NULL, UTC_TIMESTAMP() - INTERVAL 126821 MINUTE);
INSERT INTO price_snapshots (product_id, price, currency, in_stock, collected_at) VALUES
  (@p_ep_sony, 389.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 126821 MINUTE),
  (@p_ep_sony, 379.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 95215 MINUTE),
  (@p_ep_sony, 369.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 72327 MINUTE),
  (@p_ep_sony, 359.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 50532 MINUTE),
  (@p_ep_sony, 329.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 29097 MINUTE),
  (@p_ep_sony, 349.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 20379 MINUTE),
  (@p_ep_sony, 344.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 8755 MINUTE);
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_sony, 'NEW_PRODUCT', NULL, 389.00, UTC_TIMESTAMP() - INTERVAL 126821 MINUTE);
SET @e11 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_sony, 'PRICE_DROP', 389.00, 379.00, UTC_TIMESTAMP() - INTERVAL 95215 MINUTE);
SET @e12 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_sony, 'PRICE_DROP', 379.00, 369.00, UTC_TIMESTAMP() - INTERVAL 72327 MINUTE);
SET @e13 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_sony, 'PRICE_DROP', 369.00, 359.00, UTC_TIMESTAMP() - INTERVAL 50532 MINUTE);
SET @e14 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_sony, 'PRICE_DROP', 359.00, 329.00, UTC_TIMESTAMP() - INTERVAL 29097 MINUTE);
SET @e15 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_sony, 'PRICE_RISE', 329.00, 349.00, UTC_TIMESTAMP() - INTERVAL 20379 MINUTE);
SET @e16 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_sony, 'PRICE_DROP', 349.00, 344.00, UTC_TIMESTAMP() - INTERVAL 8755 MINUTE);
SET @e17 := LAST_INSERT_ID();

-- Casque sans fil Sony WH-1000XM5 - noir (Numériko)
INSERT INTO products (store_id, title, url, image, category) VALUES (@s_numeriko, 'Casque sans fil Sony WH-1000XM5 - noir', 'http://localhost:5173/demo/numeriko/casque-sans-fil-sony-wh-1000xm5.html', 'http://localhost:5173/demo/img/sony.svg', 'Audio');
SET @p_nk_sony := LAST_INSERT_ID();
INSERT INTO watchlists (user_id, product_id, store_id, added_at) VALUES (@demo_user, @p_nk_sony, NULL, UTC_TIMESTAMP() - INTERVAL 122499 MINUTE);
INSERT INTO price_snapshots (product_id, price, currency, in_stock, collected_at) VALUES
  (@p_nk_sony, 374.90, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 122499 MINUTE),
  (@p_nk_sony, 354.90, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 86534 MINUTE),
  (@p_nk_sony, 339.90, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 57834 MINUTE),
  (@p_nk_sony, 299.90, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 47663 MINUTE),
  (@p_nk_sony, 339.90, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 44757 MINUTE),
  (@p_nk_sony, 299.90, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 37492 MINUTE),
  (@p_nk_sony, 339.90, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 34586 MINUTE),
  (@p_nk_sony, 299.90, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 27681 MINUTE),
  (@p_nk_sony, 339.90, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 24775 MINUTE),
  (@p_nk_sony, 299.90, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 17510 MINUTE),
  (@p_nk_sony, 339.90, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 14604 MINUTE),
  (@p_nk_sony, 299.90, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 7339 MINUTE),
  (@p_nk_sony, 339.90, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 4433 MINUTE);
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_nk_sony, 'NEW_PRODUCT', NULL, 374.90, UTC_TIMESTAMP() - INTERVAL 122499 MINUTE);
SET @e18 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_nk_sony, 'PRICE_DROP', 374.90, 354.90, UTC_TIMESTAMP() - INTERVAL 86534 MINUTE);
SET @e19 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_nk_sony, 'PRICE_DROP', 354.90, 339.90, UTC_TIMESTAMP() - INTERVAL 57834 MINUTE);
SET @e20 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_nk_sony, 'PRICE_DROP', 339.90, 299.90, UTC_TIMESTAMP() - INTERVAL 47663 MINUTE);
SET @e21 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_nk_sony, 'PRICE_RISE', 299.90, 339.90, UTC_TIMESTAMP() - INTERVAL 44757 MINUTE);
SET @e22 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_nk_sony, 'PRICE_DROP', 339.90, 299.90, UTC_TIMESTAMP() - INTERVAL 37492 MINUTE);
SET @e23 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_nk_sony, 'PRICE_RISE', 299.90, 339.90, UTC_TIMESTAMP() - INTERVAL 34586 MINUTE);
SET @e24 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_nk_sony, 'PRICE_DROP', 339.90, 299.90, UTC_TIMESTAMP() - INTERVAL 27681 MINUTE);
SET @e25 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_nk_sony, 'PRICE_RISE', 299.90, 339.90, UTC_TIMESTAMP() - INTERVAL 24775 MINUTE);
SET @e26 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_nk_sony, 'PRICE_DROP', 339.90, 299.90, UTC_TIMESTAMP() - INTERVAL 17510 MINUTE);
SET @e27 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_nk_sony, 'PRICE_RISE', 299.90, 339.90, UTC_TIMESTAMP() - INTERVAL 14604 MINUTE);
SET @e28 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_nk_sony, 'PRICE_DROP', 339.90, 299.90, UTC_TIMESTAMP() - INTERVAL 7339 MINUTE);
SET @e29 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_nk_sony, 'PRICE_RISE', 299.90, 339.90, UTC_TIMESTAMP() - INTERVAL 4433 MINUTE);
SET @e30 := LAST_INSERT_ID();

-- Apple iPhone 15 128 Go Noir (TechMarket)
INSERT INTO products (store_id, title, url, image, category) VALUES (@s_techmarket, 'Apple iPhone 15 128 Go Noir', 'http://localhost:5173/demo/techmarket/apple-iphone-15-128-go-noir.html', 'http://localhost:5173/demo/img/iphone.svg', 'Smartphones');
SET @p_tm_iphone := LAST_INSERT_ID();
INSERT INTO watchlists (user_id, product_id, store_id, added_at) VALUES (@demo_user, @p_tm_iphone, NULL, UTC_TIMESTAMP() - INTERVAL 128348 MINUTE);
INSERT INTO price_snapshots (product_id, price, currency, in_stock, collected_at) VALUES
  (@p_tm_iphone, 969.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 128348 MINUTE),
  (@p_tm_iphone, 929.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 89477 MINUTE),
  (@p_tm_iphone, 899.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 54965 MINUTE),
  (@p_tm_iphone, 879.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 17547 MINUTE);
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_iphone, 'NEW_PRODUCT', NULL, 969.00, UTC_TIMESTAMP() - INTERVAL 128348 MINUTE);
SET @e31 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_iphone, 'PRICE_DROP', 969.00, 929.00, UTC_TIMESTAMP() - INTERVAL 89477 MINUTE);
SET @e32 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_iphone, 'PRICE_DROP', 929.00, 899.00, UTC_TIMESTAMP() - INTERVAL 54965 MINUTE);
SET @e33 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_iphone, 'PRICE_DROP', 899.00, 879.00, UTC_TIMESTAMP() - INTERVAL 17547 MINUTE);
SET @e34 := LAST_INSERT_ID();

-- iPhone 15 128 Go - Noir - Apple (ElectroPlus)
INSERT INTO products (store_id, title, url, image, category) VALUES (@s_electroplus, 'iPhone 15 128 Go - Noir - Apple', 'http://localhost:5173/demo/electroplus/iphone-15-128-go-noir.html', 'http://localhost:5173/demo/img/iphone.svg', 'Smartphones');
SET @p_ep_iphone := LAST_INSERT_ID();
INSERT INTO watchlists (user_id, product_id, store_id, added_at) VALUES (@demo_user, @p_ep_iphone, NULL, UTC_TIMESTAMP() - INTERVAL 125479 MINUTE);
INSERT INTO price_snapshots (product_id, price, currency, in_stock, collected_at) VALUES
  (@p_ep_iphone, 959.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 125479 MINUTE),
  (@p_ep_iphone, 949.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 101138 MINUTE),
  (@p_ep_iphone, 909.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 64813 MINUTE),
  (@p_ep_iphone, 899.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 43378 MINUTE),
  (@p_ep_iphone, 889.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 39019 MINUTE),
  (@p_ep_iphone, 879.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 34660 MINUTE),
  (@p_ep_iphone, 869.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 30301 MINUTE),
  (@p_ep_iphone, 859.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 25942 MINUTE),
  (@p_ep_iphone, 849.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 21943 MINUTE),
  (@p_ep_iphone, 839.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 17584 MINUTE),
  (@p_ep_iphone, 829.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 13225 MINUTE),
  (@p_ep_iphone, 819.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 8866 MINUTE),
  (@p_ep_iphone, 809.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 4507 MINUTE),
  (@p_ep_iphone, 799.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 148 MINUTE);
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_iphone, 'NEW_PRODUCT', NULL, 959.00, UTC_TIMESTAMP() - INTERVAL 125479 MINUTE);
SET @e35 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_iphone, 'PRICE_DROP', 959.00, 949.00, UTC_TIMESTAMP() - INTERVAL 101138 MINUTE);
SET @e36 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_iphone, 'PRICE_DROP', 949.00, 909.00, UTC_TIMESTAMP() - INTERVAL 64813 MINUTE);
SET @e37 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_iphone, 'PRICE_DROP', 909.00, 899.00, UTC_TIMESTAMP() - INTERVAL 43378 MINUTE);
SET @e38 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_iphone, 'PRICE_DROP', 899.00, 889.00, UTC_TIMESTAMP() - INTERVAL 39019 MINUTE);
SET @e39 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_iphone, 'PRICE_DROP', 889.00, 879.00, UTC_TIMESTAMP() - INTERVAL 34660 MINUTE);
SET @e40 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_iphone, 'PRICE_DROP', 879.00, 869.00, UTC_TIMESTAMP() - INTERVAL 30301 MINUTE);
SET @e41 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_iphone, 'PRICE_DROP', 869.00, 859.00, UTC_TIMESTAMP() - INTERVAL 25942 MINUTE);
SET @e42 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_iphone, 'PRICE_DROP', 859.00, 849.00, UTC_TIMESTAMP() - INTERVAL 21943 MINUTE);
SET @e43 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_iphone, 'PRICE_DROP', 849.00, 839.00, UTC_TIMESTAMP() - INTERVAL 17584 MINUTE);
SET @e44 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_iphone, 'PRICE_DROP', 839.00, 829.00, UTC_TIMESTAMP() - INTERVAL 13225 MINUTE);
SET @e45 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_iphone, 'PRICE_DROP', 829.00, 819.00, UTC_TIMESTAMP() - INTERVAL 8866 MINUTE);
SET @e46 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_iphone, 'PRICE_DROP', 819.00, 809.00, UTC_TIMESTAMP() - INTERVAL 4507 MINUTE);
SET @e47 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_iphone, 'PRICE_DROP', 809.00, 799.00, UTC_TIMESTAMP() - INTERVAL 148 MINUTE);
SET @e48 := LAST_INSERT_ID();

-- Apple iPhone 15 256 Go Noir (Numériko)
INSERT INTO products (store_id, title, url, image, category) VALUES (@s_numeriko, 'Apple iPhone 15 256 Go Noir', 'http://localhost:5173/demo/numeriko/apple-iphone-15-256-go-noir.html', 'http://localhost:5173/demo/img/iphone.svg', 'Smartphones');
SET @p_nk_iphone256 := LAST_INSERT_ID();
INSERT INTO watchlists (user_id, product_id, store_id, added_at) VALUES (@demo_user, @p_nk_iphone256, NULL, UTC_TIMESTAMP() - INTERVAL 124063 MINUTE);
INSERT INTO price_snapshots (product_id, price, currency, in_stock, collected_at) VALUES
  (@p_nk_iphone256, 1099.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 124063 MINUTE),
  (@p_nk_iphone256, 1069.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 79380 MINUTE),
  (@p_nk_iphone256, 1029.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 43415 MINUTE),
  (@p_nk_iphone256, 999.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 14715 MINUTE);
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_nk_iphone256, 'NEW_PRODUCT', NULL, 1099.00, UTC_TIMESTAMP() - INTERVAL 124063 MINUTE);
SET @e49 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_nk_iphone256, 'PRICE_DROP', 1099.00, 1069.00, UTC_TIMESTAMP() - INTERVAL 79380 MINUTE);
SET @e50 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_nk_iphone256, 'PRICE_DROP', 1069.00, 1029.00, UTC_TIMESTAMP() - INTERVAL 43415 MINUTE);
SET @e51 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_nk_iphone256, 'PRICE_DROP', 1029.00, 999.00, UTC_TIMESTAMP() - INTERVAL 14715 MINUTE);
SET @e52 := LAST_INSERT_ID();

-- Samsung Galaxy Tab S9 FE 128 Go Wi-Fi Gris (TechMarket)
INSERT INTO products (store_id, title, url, image, category) VALUES (@s_techmarket, 'Samsung Galaxy Tab S9 FE 128 Go Wi-Fi Gris', 'http://localhost:5173/demo/techmarket/samsung-galaxy-tab-s9-fe-128-go.html', 'http://localhost:5173/demo/img/tablette.svg', 'Tablettes');
SET @p_tm_tab := LAST_INSERT_ID();
INSERT INTO watchlists (user_id, product_id, store_id, added_at) VALUES (@demo_user, @p_tm_tab, NULL, UTC_TIMESTAMP() - INTERVAL 128459 MINUTE);
INSERT INTO price_snapshots (product_id, price, currency, in_stock, collected_at) VALUES
  (@p_tm_tab, 449.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 128459 MINUTE),
  (@p_tm_tab, 429.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 93947 MINUTE),
  (@p_tm_tab, 399.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 67793 MINUTE),
  (@p_tm_tab, 389.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 41999 MINUTE),
  (@p_tm_tab, 379.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 18751 MINUTE),
  (@p_tm_tab, 369.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 3128 MINUTE);
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_tab, 'NEW_PRODUCT', NULL, 449.00, UTC_TIMESTAMP() - INTERVAL 128459 MINUTE);
SET @e53 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_tab, 'PRICE_DROP', 449.00, 429.00, UTC_TIMESTAMP() - INTERVAL 93947 MINUTE);
SET @e54 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_tab, 'PRICE_DROP', 429.00, 399.00, UTC_TIMESTAMP() - INTERVAL 67793 MINUTE);
SET @e55 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_tab, 'PRICE_DROP', 399.00, 389.00, UTC_TIMESTAMP() - INTERVAL 41999 MINUTE);
SET @e56 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_tab, 'PRICE_DROP', 389.00, 379.00, UTC_TIMESTAMP() - INTERVAL 18751 MINUTE);
SET @e57 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_tab, 'PRICE_DROP', 379.00, 369.00, UTC_TIMESTAMP() - INTERVAL 3128 MINUTE);
SET @e58 := LAST_INSERT_ID();

-- Tablette Samsung Galaxy Tab S9 FE Wi-Fi 128 Go Gris (ElectroPlus)
INSERT INTO products (store_id, title, url, image, category) VALUES (@s_electroplus, 'Tablette Samsung Galaxy Tab S9 FE Wi-Fi 128 Go Gris', 'http://localhost:5173/demo/electroplus/tablette-samsung-galaxy-tab-s9-fe.html', 'http://localhost:5173/demo/img/tablette.svg', 'Tablettes');
SET @p_ep_tab := LAST_INSERT_ID();
INSERT INTO watchlists (user_id, product_id, store_id, added_at) VALUES (@demo_user, @p_ep_tab, NULL, UTC_TIMESTAMP() - INTERVAL 121231 MINUTE);
INSERT INTO price_snapshots (product_id, price, currency, in_stock, collected_at) VALUES
  (@p_ep_tab, 439.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 121231 MINUTE),
  (@p_ep_tab, 409.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 75095 MINUTE),
  (@p_ep_tab, 399.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 47848 MINUTE),
  (@p_ep_tab, 389.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 26053 MINUTE),
  (@p_ep_tab, 384.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 11523 MINUTE);
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_tab, 'NEW_PRODUCT', NULL, 439.00, UTC_TIMESTAMP() - INTERVAL 121231 MINUTE);
SET @e59 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_tab, 'PRICE_DROP', 439.00, 409.00, UTC_TIMESTAMP() - INTERVAL 75095 MINUTE);
SET @e60 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_tab, 'PRICE_DROP', 409.00, 399.00, UTC_TIMESTAMP() - INTERVAL 47848 MINUTE);
SET @e61 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_tab, 'PRICE_DROP', 399.00, 389.00, UTC_TIMESTAMP() - INTERVAL 26053 MINUTE);
SET @e62 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_tab, 'PRICE_DROP', 389.00, 384.00, UTC_TIMESTAMP() - INTERVAL 11523 MINUTE);
SET @e63 := LAST_INSERT_ID();

-- Console Nintendo Switch OLED Blanche (TechMarket)
INSERT INTO products (store_id, title, url, image, category) VALUES (@s_techmarket, 'Console Nintendo Switch OLED Blanche', 'http://localhost:5173/demo/techmarket/console-nintendo-switch-oled.html', 'http://localhost:5173/demo/img/console.svg', 'Consoles');
SET @p_tm_switch := LAST_INSERT_ID();
INSERT INTO watchlists (user_id, product_id, store_id, added_at) VALUES (@demo_user, @p_tm_switch, NULL, UTC_TIMESTAMP() - INTERVAL 128173 MINUTE);
INSERT INTO price_snapshots (product_id, price, currency, in_stock, collected_at) VALUES
  (@p_tm_switch, 349.99, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 128173 MINUTE),
  (@p_tm_switch, 339.99, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 66414 MINUTE),
  (@p_tm_switch, 339.99, 'EUR', FALSE, UTC_TIMESTAMP() - INTERVAL 17372 MINUTE),
  (@p_tm_switch, 329.99, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 7201 MINUTE);
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_switch, 'NEW_PRODUCT', NULL, 349.99, UTC_TIMESTAMP() - INTERVAL 128173 MINUTE);
SET @e64 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_switch, 'PRICE_DROP', 349.99, 339.99, UTC_TIMESTAMP() - INTERVAL 66414 MINUTE);
SET @e65 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_switch, 'OUT_OF_STOCK', NULL, NULL, UTC_TIMESTAMP() - INTERVAL 17372 MINUTE);
SET @e66 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_switch, 'PRICE_DROP', 339.99, 329.99, UTC_TIMESTAMP() - INTERVAL 7201 MINUTE);
SET @e67 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_switch, 'BACK_IN_STOCK', NULL, NULL, UTC_TIMESTAMP() - INTERVAL 7201 MINUTE);
SET @e68 := LAST_INSERT_ID();

-- Nintendo Switch modèle OLED - Blanche (ElectroPlus)
INSERT INTO products (store_id, title, url, image, category) VALUES (@s_electroplus, 'Nintendo Switch modèle OLED - Blanche', 'http://localhost:5173/demo/electroplus/nintendo-switch-oled-blanche.html', 'http://localhost:5173/demo/img/console.svg', 'Consoles');
SET @p_ep_switch := LAST_INSERT_ID();
INSERT INTO watchlists (user_id, product_id, store_id, added_at) VALUES (@demo_user, @p_ep_switch, NULL, UTC_TIMESTAMP() - INTERVAL 119852 MINUTE);
INSERT INTO price_snapshots (product_id, price, currency, in_stock, collected_at) VALUES
  (@p_ep_switch, 344.99, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 119852 MINUTE),
  (@p_ep_switch, 334.99, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 56280 MINUTE),
  (@p_ep_switch, 329.99, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 21768 MINUTE);
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_switch, 'NEW_PRODUCT', NULL, 344.99, UTC_TIMESTAMP() - INTERVAL 119852 MINUTE);
SET @e69 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_switch, 'PRICE_DROP', 344.99, 334.99, UTC_TIMESTAMP() - INTERVAL 56280 MINUTE);
SET @e70 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_switch, 'PRICE_DROP', 334.99, 329.99, UTC_TIMESTAMP() - INTERVAL 21768 MINUTE);
SET @e71 := LAST_INSERT_ID();

-- Console Nintendo Switch OLED (blanche) (Numériko)
INSERT INTO products (store_id, title, url, image, category) VALUES (@s_numeriko, 'Console Nintendo Switch OLED (blanche)', 'http://localhost:5173/demo/numeriko/console-switch-oled-blanche.html', 'http://localhost:5173/demo/img/console.svg', 'Consoles');
SET @p_nk_switch := LAST_INSERT_ID();
INSERT INTO watchlists (user_id, product_id, store_id, added_at) VALUES (@demo_user, @p_nk_switch, NULL, UTC_TIMESTAMP() - INTERVAL 115530 MINUTE);
INSERT INTO price_snapshots (product_id, price, currency, in_stock, collected_at) VALUES
  (@p_nk_switch, 339.90, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 115530 MINUTE),
  (@p_nk_switch, 329.90, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 37788 MINUTE),
  (@p_nk_switch, 344.90, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 2916 MINUTE);
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_nk_switch, 'NEW_PRODUCT', NULL, 339.90, UTC_TIMESTAMP() - INTERVAL 115530 MINUTE);
SET @e72 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_nk_switch, 'PRICE_DROP', 339.90, 329.90, UTC_TIMESTAMP() - INTERVAL 37788 MINUTE);
SET @e73 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_nk_switch, 'PRICE_RISE', 329.90, 344.90, UTC_TIMESTAMP() - INTERVAL 2916 MINUTE);
SET @e74 := LAST_INSERT_ID();

-- Aspirateur balai Dyson V15 Detect Absolute (TechMarket)
INSERT INTO products (store_id, title, url, image, category) VALUES (@s_techmarket, 'Aspirateur balai Dyson V15 Detect Absolute', 'http://localhost:5173/demo/techmarket/dyson-v15-detect-absolute.html', 'http://localhost:5173/demo/img/dyson.svg', 'Électroménager');
SET @p_tm_dyson := LAST_INSERT_ID();
INSERT INTO watchlists (user_id, product_id, store_id, added_at) VALUES (@demo_user, @p_tm_dyson, NULL, UTC_TIMESTAMP() - INTERVAL 128284 MINUTE);
INSERT INTO price_snapshots (product_id, price, currency, in_stock, collected_at) VALUES
  (@p_tm_dyson, 699.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 128284 MINUTE),
  (@p_tm_dyson, 689.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 109755 MINUTE),
  (@p_tm_dyson, 679.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 90866 MINUTE),
  (@p_tm_dyson, 669.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 74883 MINUTE),
  (@p_tm_dyson, 659.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 57807 MINUTE),
  (@p_tm_dyson, 649.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 38918 MINUTE),
  (@p_tm_dyson, 64.90, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 5859 MINUTE),
  (@p_tm_dyson, 649.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 4406 MINUTE),
  (@p_tm_dyson, 629.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 1500 MINUTE);
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_dyson, 'NEW_PRODUCT', NULL, 699.00, UTC_TIMESTAMP() - INTERVAL 128284 MINUTE);
SET @e75 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_dyson, 'PRICE_DROP', 699.00, 689.00, UTC_TIMESTAMP() - INTERVAL 109755 MINUTE);
SET @e76 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_dyson, 'PRICE_DROP', 689.00, 679.00, UTC_TIMESTAMP() - INTERVAL 90866 MINUTE);
SET @e77 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_dyson, 'PRICE_DROP', 679.00, 669.00, UTC_TIMESTAMP() - INTERVAL 74883 MINUTE);
SET @e78 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_dyson, 'PRICE_DROP', 669.00, 659.00, UTC_TIMESTAMP() - INTERVAL 57807 MINUTE);
SET @e79 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_dyson, 'PRICE_DROP', 659.00, 649.00, UTC_TIMESTAMP() - INTERVAL 38918 MINUTE);
SET @e80 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_dyson, 'PRICE_DROP', 649.00, 64.90, UTC_TIMESTAMP() - INTERVAL 5859 MINUTE);
SET @e81 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_dyson, 'PRICE_ANOMALY', 674.00, 64.90, UTC_TIMESTAMP() - INTERVAL 5859 MINUTE);
SET @e82 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_dyson, 'PRICE_RISE', 64.90, 649.00, UTC_TIMESTAMP() - INTERVAL 4406 MINUTE);
SET @e83 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_dyson, 'PRICE_DROP', 649.00, 629.00, UTC_TIMESTAMP() - INTERVAL 1500 MINUTE);
SET @e84 := LAST_INSERT_ID();

-- Dyson V15 Detect Absolute - Aspirateur balai sans fil (ElectroPlus)
INSERT INTO products (store_id, title, url, image, category) VALUES (@s_electroplus, 'Dyson V15 Detect Absolute - Aspirateur balai sans fil', 'http://localhost:5173/demo/electroplus/dyson-v15-detect.html', 'http://localhost:5173/demo/img/dyson.svg', 'Électroménager');
SET @p_ep_dyson := LAST_INSERT_ID();
INSERT INTO watchlists (user_id, product_id, store_id, added_at) VALUES (@demo_user, @p_ep_dyson, NULL, UTC_TIMESTAMP() - INTERVAL 118150 MINUTE);
INSERT INTO price_snapshots (product_id, price, currency, in_stock, collected_at) VALUES
  (@p_ep_dyson, 689.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 118150 MINUTE),
  (@p_ep_dyson, 669.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 83638 MINUTE),
  (@p_ep_dyson, 649.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 52032 MINUTE),
  (@p_ep_dyson, 639.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 27691 MINUTE),
  (@p_ep_dyson, 619.00, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 7349 MINUTE);
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_dyson, 'NEW_PRODUCT', NULL, 689.00, UTC_TIMESTAMP() - INTERVAL 118150 MINUTE);
SET @e85 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_dyson, 'PRICE_DROP', 689.00, 669.00, UTC_TIMESTAMP() - INTERVAL 83638 MINUTE);
SET @e86 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_dyson, 'PRICE_DROP', 669.00, 649.00, UTC_TIMESTAMP() - INTERVAL 52032 MINUTE);
SET @e87 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_dyson, 'PRICE_DROP', 649.00, 639.00, UTC_TIMESTAMP() - INTERVAL 27691 MINUTE);
SET @e88 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_ep_dyson, 'PRICE_DROP', 639.00, 619.00, UTC_TIMESTAMP() - INTERVAL 7349 MINUTE);
SET @e89 := LAST_INSERT_ID();

-- Souris Logitech MX Master 3S Graphite (TechMarket)
INSERT INTO products (store_id, title, url, image, category) VALUES (@s_techmarket, 'Souris Logitech MX Master 3S Graphite', 'http://localhost:5173/demo/techmarket/souris-logitech-mx-master-3s.html', 'http://localhost:5173/demo/img/souris.svg', 'Accessoires');
SET @p_tm_mx := LAST_INSERT_ID();
INSERT INTO watchlists (user_id, product_id, store_id, added_at) VALUES (@demo_user, @p_tm_mx, NULL, UTC_TIMESTAMP() - INTERVAL 128358 MINUTE);
INSERT INTO price_snapshots (product_id, price, currency, in_stock, collected_at) VALUES
  (@p_tm_mx, 109.99, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 128358 MINUTE),
  (@p_tm_mx, 99.99, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 77863 MINUTE),
  (@p_tm_mx, 94.99, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 33180 MINUTE),
  (@p_tm_mx, 89.99, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 8839 MINUTE);
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_mx, 'NEW_PRODUCT', NULL, 109.99, UTC_TIMESTAMP() - INTERVAL 128358 MINUTE);
SET @e90 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_mx, 'PRICE_DROP', 109.99, 99.99, UTC_TIMESTAMP() - INTERVAL 77863 MINUTE);
SET @e91 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_mx, 'PRICE_DROP', 99.99, 94.99, UTC_TIMESTAMP() - INTERVAL 33180 MINUTE);
SET @e92 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_tm_mx, 'PRICE_DROP', 94.99, 89.99, UTC_TIMESTAMP() - INTERVAL 8839 MINUTE);
SET @e93 := LAST_INSERT_ID();

-- Logitech MX Master 3S souris sans fil - Graphite (Numériko)
INSERT INTO products (store_id, title, url, image, category) VALUES (@s_numeriko, 'Logitech MX Master 3S souris sans fil - Graphite', 'http://localhost:5173/demo/numeriko/logitech-mx-master-3s.html', 'http://localhost:5173/demo/img/souris.svg', 'Accessoires');
SET @p_nk_mx := LAST_INSERT_ID();
INSERT INTO watchlists (user_id, product_id, store_id, added_at) VALUES (@demo_user, @p_nk_mx, NULL, UTC_TIMESTAMP() - INTERVAL 116771 MINUTE);
INSERT INTO price_snapshots (product_id, price, currency, in_stock, collected_at) VALUES
  (@p_nk_mx, 114.90, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 116771 MINUTE),
  (@p_nk_mx, 104.90, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 69182 MINUTE),
  (@p_nk_mx, 99.90, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 28858 MINUTE),
  (@p_nk_mx, 92.90, 'EUR', TRUE, UTC_TIMESTAMP() - INTERVAL 4517 MINUTE);
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_nk_mx, 'NEW_PRODUCT', NULL, 114.90, UTC_TIMESTAMP() - INTERVAL 116771 MINUTE);
SET @e94 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_nk_mx, 'PRICE_DROP', 114.90, 104.90, UTC_TIMESTAMP() - INTERVAL 69182 MINUTE);
SET @e95 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_nk_mx, 'PRICE_DROP', 104.90, 99.90, UTC_TIMESTAMP() - INTERVAL 28858 MINUTE);
SET @e96 := LAST_INSERT_ID();
INSERT INTO events (product_id, type, old_value, new_value, occurred_at) VALUES (@p_nk_mx, 'PRICE_DROP', 99.90, 92.90, UTC_TIMESTAMP() - INTERVAL 4517 MINUTE);
SET @e97 := LAST_INSERT_ID();

-- ── 5. Alertes et historique des alertes déclenchées (emails envoyés) ─────
INSERT INTO alerts (user_id, product_id, type, threshold, channel, active, created_at) VALUES (@demo_user, @p_tm_sony, 'PRICE_DROP', 5.00, 'EMAIL', TRUE, UTC_TIMESTAMP() - INTERVAL 115200 MINUTE);
SET @a1 := LAST_INSERT_ID();
INSERT INTO alert_notifications (user_id, alert_id, product_id, event_id, type, channel, delivered, old_value, new_value, currency, triggered_at) VALUES (@demo_user, @a1, @p_tm_sony, @e6, 'PRICE_DROP', 'EMAIL', TRUE, 339.99, 299.99, 'EUR', UTC_TIMESTAMP() - INTERVAL 30513 MINUTE);
INSERT INTO alerts (user_id, product_id, type, threshold, channel, active, created_at) VALUES (@demo_user, @p_tm_sony, 'PRICE_ANOMALY', NULL, 'EMAIL', TRUE, UTC_TIMESTAMP() - INTERVAL 115200 MINUTE);
SET @a2 := LAST_INSERT_ID();
INSERT INTO alert_notifications (user_id, alert_id, product_id, event_id, type, channel, delivered, old_value, new_value, currency, triggered_at) VALUES (@demo_user, @a2, @p_tm_sony, @e7, 'PRICE_ANOMALY', 'EMAIL', TRUE, 359.99, 299.99, 'EUR', UTC_TIMESTAMP() - INTERVAL 30513 MINUTE);
INSERT INTO alerts (user_id, product_id, type, threshold, channel, active, created_at) VALUES (@demo_user, @p_ep_iphone, 'PRICE_DROP', 4.00, 'EMAIL', TRUE, UTC_TIMESTAMP() - INTERVAL 108000 MINUTE);
SET @a3 := LAST_INSERT_ID();
INSERT INTO alert_notifications (user_id, alert_id, product_id, event_id, type, channel, delivered, old_value, new_value, currency, triggered_at) VALUES (@demo_user, @a3, @p_ep_iphone, @e37, 'PRICE_DROP', 'EMAIL', TRUE, 949.00, 909.00, 'EUR', UTC_TIMESTAMP() - INTERVAL 64813 MINUTE);
INSERT INTO alerts (user_id, product_id, type, threshold, channel, active, created_at) VALUES (@demo_user, @p_tm_mx, 'PRICE_DROP', 5.00, 'EMAIL', TRUE, UTC_TIMESTAMP() - INTERVAL 86400 MINUTE);
SET @a4 := LAST_INSERT_ID();
INSERT INTO alert_notifications (user_id, alert_id, product_id, event_id, type, channel, delivered, old_value, new_value, currency, triggered_at) VALUES (@demo_user, @a4, @p_tm_mx, @e91, 'PRICE_DROP', 'EMAIL', TRUE, 109.99, 99.99, 'EUR', UTC_TIMESTAMP() - INTERVAL 77863 MINUTE);
INSERT INTO alert_notifications (user_id, alert_id, product_id, event_id, type, channel, delivered, old_value, new_value, currency, triggered_at) VALUES (@demo_user, @a4, @p_tm_mx, @e92, 'PRICE_DROP', 'EMAIL', TRUE, 99.99, 94.99, 'EUR', UTC_TIMESTAMP() - INTERVAL 33180 MINUTE);
INSERT INTO alert_notifications (user_id, alert_id, product_id, event_id, type, channel, delivered, old_value, new_value, currency, triggered_at) VALUES (@demo_user, @a4, @p_tm_mx, @e93, 'PRICE_DROP', 'EMAIL', TRUE, 94.99, 89.99, 'EUR', UTC_TIMESTAMP() - INTERVAL 8839 MINUTE);
INSERT INTO alerts (user_id, product_id, type, threshold, channel, active, created_at) VALUES (@demo_user, @p_tm_dyson, 'PRICE_ANOMALY', NULL, 'EMAIL', TRUE, UTC_TIMESTAMP() - INTERVAL 86400 MINUTE);
SET @a5 := LAST_INSERT_ID();
INSERT INTO alert_notifications (user_id, alert_id, product_id, event_id, type, channel, delivered, old_value, new_value, currency, triggered_at) VALUES (@demo_user, @a5, @p_tm_dyson, @e82, 'PRICE_ANOMALY', 'EMAIL', TRUE, 674.00, 64.90, 'EUR', UTC_TIMESTAMP() - INTERVAL 5859 MINUTE);
INSERT INTO alerts (user_id, product_id, type, threshold, channel, active, created_at) VALUES (@demo_user, @p_nk_switch, 'PRICE_RISE', NULL, 'EMAIL', TRUE, UTC_TIMESTAMP() - INTERVAL 57600 MINUTE);
SET @a6 := LAST_INSERT_ID();
INSERT INTO alert_notifications (user_id, alert_id, product_id, event_id, type, channel, delivered, old_value, new_value, currency, triggered_at) VALUES (@demo_user, @a6, @p_nk_switch, @e74, 'PRICE_RISE', 'EMAIL', TRUE, 329.90, 344.90, 'EUR', UTC_TIMESTAMP() - INTERVAL 2916 MINUTE);
INSERT INTO alerts (user_id, product_id, type, threshold, channel, active, created_at) VALUES (@demo_user, @p_tm_switch, 'OUT_OF_STOCK', NULL, 'EMAIL', TRUE, UTC_TIMESTAMP() - INTERVAL 43200 MINUTE);
SET @a7 := LAST_INSERT_ID();
INSERT INTO alert_notifications (user_id, alert_id, product_id, event_id, type, channel, delivered, old_value, new_value, currency, triggered_at) VALUES (@demo_user, @a7, @p_tm_switch, @e66, 'OUT_OF_STOCK', 'EMAIL', TRUE, 339.99, 339.99, 'EUR', UTC_TIMESTAMP() - INTERVAL 17372 MINUTE);
INSERT INTO alerts (user_id, product_id, type, threshold, channel, active, created_at) VALUES (@demo_user, @p_tm_switch, 'BACK_IN_STOCK', NULL, 'EMAIL', TRUE, UTC_TIMESTAMP() - INTERVAL 43200 MINUTE);
SET @a8 := LAST_INSERT_ID();
INSERT INTO alert_notifications (user_id, alert_id, product_id, event_id, type, channel, delivered, old_value, new_value, currency, triggered_at) VALUES (@demo_user, @a8, @p_tm_switch, @e68, 'BACK_IN_STOCK', 'EMAIL', TRUE, 329.99, 329.99, 'EUR', UTC_TIMESTAMP() - INTERVAL 7201 MINUTE);
INSERT INTO alerts (user_id, product_id, type, threshold, channel, active, created_at) VALUES (@demo_user, @p_tm_tab, 'PRICE_DROP', 10.00, 'EMAIL', FALSE, UTC_TIMESTAMP() - INTERVAL 72000 MINUTE);
SET @a9 := LAST_INSERT_ID();

COMMIT;
