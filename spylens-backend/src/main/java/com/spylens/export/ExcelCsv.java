package com.spylens.export;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * US30 — fichier CSV qui s'ouvre correctement dans Excel en français (double-clic) :
 * <ul>
 *   <li>UTF-8 avec BOM (sinon Excel affiche « CanapÃ© » au lieu de « Canapé ») ;</li>
 *   <li>séparateur « ; » (séparateur de liste d'Excel en français) ;</li>
 *   <li>virgule décimale (129,90) et dates jj/mm/aaaa hh:mm, heure de Paris ;</li>
 *   <li>fins de ligne CRLF ;</li>
 *   <li>cellules contenant ; " ou un retour à la ligne entre guillemets, guillemets doublés ;</li>
 *   <li>protection contre l'injection de formules : un texte qui commence par = + - @
 *       (ou tabulation / retour chariot) est préfixé d'une apostrophe, Excel ne l'exécute pas.</li>
 * </ul>
 */
public final class ExcelCsv {

    public static final char SEPARATOR = ';';
    private static final String BOM = "﻿";
    private static final String EOL = "\r\n";
    public static final ZoneId ZONE = ZoneId.of("Europe/Paris");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.FRANCE).withZone(ZONE);

    private final List<String> lines = new ArrayList<>();

    /** Cellule déjà mise en forme (texte échappé ou nombre). */
    public record Cell(String raw) {}

    public static Cell text(String value) {
        if (value == null || value.isEmpty()) return new Cell("");
        String v = value;
        if ("=+-@\t\r".indexOf(v.charAt(0)) >= 0) v = "'" + v;          // injection de formule
        boolean quote = v.indexOf(SEPARATOR) >= 0 || v.indexOf('"') >= 0 || v.indexOf('\n') >= 0
                || v.indexOf('\r') >= 0 || !v.equals(v.strip());
        return new Cell(quote ? '"' + v.replace("\"", "\"\"") + '"' : v);
    }

    /** Nombre avec virgule décimale (pas de séparateur de milliers : Excel le relit comme un nombre). */
    public static Cell number(Number value, int decimals) {
        if (value == null) return new Cell("");
        return new Cell(String.format(Locale.ROOT, "%." + decimals + "f", value.doubleValue()).replace('.', ','));
    }

    public static Cell date(Instant instant) {
        return new Cell(instant == null ? "" : DATE.format(instant));
    }

    public ExcelCsv row(Cell... cells) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) sb.append(SEPARATOR);
            sb.append(cells[i].raw());
        }
        lines.add(sb.toString());
        return this;
    }

    public ExcelCsv header(String... titles) {
        return row(java.util.Arrays.stream(titles).map(ExcelCsv::text).toArray(Cell[]::new));
    }

    public int dataRows() {
        return Math.max(0, lines.size() - 1);
    }

    public byte[] toBytes() {
        return (BOM + String.join(EOL, lines) + EOL).getBytes(StandardCharsets.UTF_8);
    }
}
