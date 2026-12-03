package com.dulo.domain.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class SearchTextTest {

    @Test
    void foldsCaseAccentsAndCyrillic() {
        assertThat(SearchText.fold("Иван")).isEqualTo("ivan");
        assertThat(SearchText.fold("Iván")).isEqualTo("ivan");
        assertThat(SearchText.fold("IVAN")).isEqualTo("ivan");
        // Bulgaria's official transliteration.
        assertThat(SearchText.fold("Щерьо Йорданов Цветков"))
                .isEqualTo("shteryo yordanov tsvetkov");
        assertThat(SearchText.fold("Жълтуша Юлиянова")).isEqualTo("zhaltusha yuliyanova");
        // Other Cyrillic alphabets, and Latin letters without a decomposition.
        assertThat(SearchText.fold("Фёдор Јовановић")).isEqualTo("fedor jovanovic");
        assertThat(SearchText.fold("Łódź Straße Ørsted")).isEqualTo("lodz strasse orsted");
    }

    @Test
    void foldsALetterAndItsAccentTypedApart() {
        // и followed by a combining breve is й.
        assertThat(SearchText.fold("Сергей")).isEqualTo("sergey");
        assertThat(SearchText.fold("José")).isEqualTo("jose");
    }

    @Test
    void sortableTextDropsLatinAccentsAndKeepsCyrillic() {
        assertThat(SearchText.sortable("Ána Łukasz Straße")).isEqualTo("ana lukasz strase");
        assertThat(SearchText.sortable("Йордан Ёлкин")).isEqualTo("йордан ёлкин");
        // Unicode puts the Bulgarian alphabet in order.
        assertThat(SearchText.sortable("Ъгъл")).isLessThan(SearchText.sortable("Юлия"));
        assertThat(SearchText.sortable("zora")).isLessThan(SearchText.sortable("Борис"));
    }

    @Test
    void foldedAndSortableTextsStayInTheirColumns() {
        // U+FDFA decomposes into 18 characters.
        final String expanding = "\uFDFA".repeat(10);

        assertThat(SearchText.fold(expanding)).hasSizeLessThanOrEqualTo(30);
        assertThat(SearchText.fold("щ".repeat(100))).isEqualTo("sht".repeat(100));
        assertThat(SearchText.sortable(expanding)).hasSize(10);
        assertThat(SearchText.sortable("ßæ")).isEqualTo("sa");
    }

    @Test
    void collapsesWhitespace() {
        assertThat(SearchText.fold("  Мария \t Петрова\n")).isEqualTo("mariya petrova");
        assertThat(SearchText.fold(" ")).isEmpty();
    }

    @Test
    void keysJoinTheValuesThatAreThere() {
        assertThat(SearchText.key("Иван Петров", "ivan@example.com"))
                .isEqualTo("ivan petrov ivan@example.com");
        assertThat(SearchText.key(null, "Elena@Example.com")).isEqualTo("elena@example.com");
        assertThat(SearchText.key(null, " ")).isEmpty();
    }

    @Test
    void termsAreTheFoldedWordsOnce() {
        assertThat(SearchText.terms("  Петров  ivan petrov ")).containsExactly("petrov", "ivan");
        assertThat(SearchText.terms(" ")).isEmpty();
        assertThat(SearchText.terms(null)).isEmpty();
    }

    @Test
    void searchesAreFoldedWordsAndShort() {
        assertThat(SearchText.terms("  MÜller  Иван ")).containsExactly("muller", "ivan");
        assertThat(SearchText.terms(" ")).isEmpty();
        assertThat(SearchText.terms(null)).isEmpty();
        assertThatThrownBy(() -> SearchText.terms("x".repeat(SearchText.MAX_SEARCH_LENGTH + 1)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
