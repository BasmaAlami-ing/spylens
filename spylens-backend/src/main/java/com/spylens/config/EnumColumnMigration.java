package com.spylens.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.DatabaseMetaData;
import java.util.List;
import java.util.Map;

/**
 * Convertit les anciennes colonnes {@code ENUM(...)} MySQL en {@code VARCHAR}.
 *
 * <p>Hibernate 6 créait les énumérations Java en type ENUM natif sur MySQL, et
 * {@code ddl-auto=update} ne modifie jamais une colonne existante : ajouter une
 * valeur (ex. PRICE_ANOMALY, US23) provoquait « Data truncated for column 'type' ».
 * Les entités sont désormais mappées en VARCHAR (comme dans schema.sql) ; ce composant
 * met à niveau les bases déjà créées. Les données sont conservées.
 *
 * <p>Ne fait rien hors MySQL (H2 des tests) ni si les colonnes sont déjà en VARCHAR.
 * S'exécute au démarrage, avant le premier passage du planificateur.
 */
@Component
public class EnumColumnMigration {

    private static final Logger log = LoggerFactory.getLogger(EnumColumnMigration.class);

    /** table → (colonne → longueur VARCHAR) */
    private static final Map<String, Map<String, Integer>> COLUMNS = Map.of(
            "alerts",          Map.of("type", 30, "channel", 10),
            "events",          Map.of("type", 30),
            "stores",          Map.of("platform", 20),
            "product_matches", Map.of("status", 10));

    private final JdbcTemplate jdbc;

    public EnumColumnMigration(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    public void migrate() {
        String product = jdbc.execute((java.sql.Connection c) -> {
            DatabaseMetaData md = c.getMetaData();
            return md.getDatabaseProductName();
        });
        if (product == null || !product.toLowerCase().contains("mysql")) return;

        List<Map<String, Object>> enums = jdbc.queryForList("""
                SELECT table_name AS t, column_name AS c
                FROM information_schema.columns
                WHERE table_schema = DATABASE() AND data_type = 'enum'""");

        for (Map<String, Object> row : enums) {
            String table  = String.valueOf(row.get("t"));
            String column = String.valueOf(row.get("c"));
            Integer length = COLUMNS.getOrDefault(table, Map.of()).get(column);
            if (length == null) continue;

            jdbc.execute("ALTER TABLE `" + table + "` MODIFY `" + column + "` VARCHAR(" + length + ") NOT NULL");
            log.info("Migration : {}.{} ENUM → VARCHAR({})", table, column, length);
        }
    }
}
