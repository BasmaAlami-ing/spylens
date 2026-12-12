package com.spylens.comparison;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** US22 — score de similarité (nom + attributs). */
class SimilarityMatcherTest {

    private final SimilarityMatcher matcher = new SimilarityMatcher(0.75);

    private double score(String a, String b) { return matcher.score(a, b); }

    // ── Rapprochés automatiquement ───────────────────────────────────────
    @Test
    void same_name_ignoring_case_accents_and_punctuation() {
        assertThat(score("Chaise Scandinave – OAK !", "chaise scandinave oak")).isEqualTo(1.0);
        assertThat(score("Crème hydratante", "CREME HYDRATANTE")).isEqualTo(1.0);
    }

    @Test
    void word_order_does_not_matter() {
        assertThat(score("Chaise Scandinave Oak", "Oak Chaise Scandinave")).isEqualTo(1.0);
    }

    @Test
    void one_letter_typo_or_plural_is_tolerated() {
        assertThat(score("Chaise Scandinave Oak", "Chaise Scandinav Oak")).isGreaterThanOrEqualTo(0.9);
        assertThat(score("Chaises scandinaves oak", "Chaise scandinave oak")).isGreaterThanOrEqualTo(0.9);
    }

    @Test
    void matching_attributes_count_as_agreement() {
        double s = score("Crème hydratante 50 ml", "Creme Hydratante 50ml");
        assertThat(s).isEqualTo(1.0);
        assertThat(score("Gourde inox 0,5 L", "Gourde inox 500 ml")).isEqualTo(1.0);
    }

    // ── Écartés ──────────────────────────────────────────────────────────
    @Test
    void different_quantity_is_not_the_same_product() {
        assertThat(score("Crème hydratante 50 ml", "Crème hydratante 100 ml")).isLessThan(0.75);
        assertThat(score("Clé USB 64 Go", "Clé USB 128 Go")).isLessThan(0.75);
    }

    @Test
    void different_size_or_color_lowers_the_score() {
        assertThat(score("T-shirt coton noir M", "T-shirt coton noir XL")).isLessThan(0.75);
        assertThat(score("T-shirt coton noir", "T-shirt coton blanc")).isLessThan(0.75);
        assertThat(score("T-shirt coton noir", "Black T-shirt coton")).isEqualTo(1.0);
    }

    @Test
    void different_model_number_is_not_matched() {
        assertThat(score("iPhone 15 128 Go", "iPhone 14 128 Go")).isLessThan(0.75);
    }

    @Test
    void unrelated_products_score_low() {
        assertThat(score("Chaise Scandinave Oak", "Table basse")).isLessThan(0.3);
        assertThat(score("Chaise Scandinave Oak", "")).isZero();
    }

    @Test
    void close_but_different_name_is_a_suggestion() {
        double s = score("Chaise scandinave oak", "Chaise scandinave chêne");
        assertThat(s).isBetween(0.4, 0.75);
    }

    // ── Extraction des attributs ─────────────────────────────────────────
    @Test
    void features_are_extracted_from_title() {
        TitleFeatures f = TitleFeatures.of("Crème Hydratante Bio 1,5 L - Blanc taille 42");
        assertThat(f.words()).containsExactly("bio", "creme", "hydratante");
        assertThat(f.quantities()).isEqualTo(Map.of("volume", 1500.0));
        assertThat(f.colors()).isEqualTo(Set.of("white"));
        assertThat(f.sizes()).isEqualTo(Set.of("42"));
    }
}
