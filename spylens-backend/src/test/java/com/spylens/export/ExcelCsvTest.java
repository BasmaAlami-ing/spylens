package com.spylens.export;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/** US30 — format CSV pour Excel en français. */
class ExcelCsvTest {

    private static String raw(ExcelCsv.Cell c) { return c.raw(); }

    @Test
    void file_starts_with_utf8_bom_and_uses_semicolons_and_crlf() {
        byte[] bytes = new ExcelCsv().header("Produit", "Prix").row(ExcelCsv.text("Canapé"), ExcelCsv.number(12.5, 2)).toBytes();
        assertThat(bytes[0]).isEqualTo((byte) 0xEF);
        assertThat(bytes[1]).isEqualTo((byte) 0xBB);
        assertThat(bytes[2]).isEqualTo((byte) 0xBF);
        assertThat(new String(bytes, StandardCharsets.UTF_8)).isEqualTo("﻿Produit;Prix\r\nCanapé;12,50\r\n");
    }

    @Test
    void numbers_use_a_decimal_comma_without_thousands_separator() {
        assertThat(raw(ExcelCsv.number(new BigDecimal("1299.99"), 2))).isEqualTo("1299,99");
        assertThat(raw(ExcelCsv.number(-23.08, 1))).isEqualTo("-23,1");    // un nombre négatif reste un nombre
        assertThat(raw(ExcelCsv.number(null, 2))).isEmpty();
    }

    @Test
    void dates_are_french_in_paris_time() {
        // 12/12/2026 08:00 UTC = 09:00 à Paris (heure d'hiver)
        assertThat(raw(ExcelCsv.date(Instant.parse("2026-12-12T08:00:00Z")))).isEqualTo("12/12/2026 09:00");
        // 01/07/2026 08:00 UTC = 10:00 à Paris (heure d'été)
        assertThat(raw(ExcelCsv.date(Instant.parse("2026-07-01T08:00:00Z")))).isEqualTo("01/07/2026 10:00");
    }

    @Test
    void separators_quotes_and_line_breaks_are_escaped() {
        assertThat(raw(ExcelCsv.text("Canapé \"Oslo\"; 3 places"))).isEqualTo("\"Canapé \"\"Oslo\"\"; 3 places\"");
        assertThat(raw(ExcelCsv.text("ligne 1\nligne 2"))).isEqualTo("\"ligne 1\nligne 2\"");
        assertThat(raw(ExcelCsv.text("simple"))).isEqualTo("simple");
        assertThat(raw(ExcelCsv.text(null))).isEmpty();
    }

    @Test
    void formulas_are_neutralised() {
        assertThat(raw(ExcelCsv.text("=HYPERLINK(\"http://x\")"))).startsWith("\"'=HYPERLINK");
        assertThat(raw(ExcelCsv.text("+33 6 00"))).isEqualTo("'+33 6 00");
        assertThat(raw(ExcelCsv.text("-10 % aujourd'hui"))).isEqualTo("'-10 % aujourd'hui");
        assertThat(raw(ExcelCsv.text("@SUM(A1)"))).isEqualTo("'@SUM(A1)");
    }
}
