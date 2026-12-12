package com.spylens.comparison;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ExactTitleMatcherTest {

    @Test
    void ignores_case_accents_and_punctuation() {
        assertThat(ExactTitleMatcher.normalize("Chaise Scandinave – OAK !"))
                .isEqualTo(ExactTitleMatcher.normalize("chaise scandinave oak"));
        assertThat(ExactTitleMatcher.normalize("Crème Hydratante 50ml"))
                .isEqualTo("creme hydratante 50ml");
    }

    @Test
    void different_names_do_not_match() {
        assertThat(ExactTitleMatcher.normalize("Chaise Oak"))
                .isNotEqualTo(ExactTitleMatcher.normalize("Chaise Oak XL"));
    }

    @Test
    void null_title_is_empty() {
        assertThat(ExactTitleMatcher.normalize(null)).isEmpty();
    }
}
