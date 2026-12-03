package com.dulo.domain.shared;

import org.jspecify.annotations.Nullable;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Folds text for searching and sorting. For searching: lower case, without accents, and with
 * Cyrillic letters written in Latin ones, so "ivan" finds "Иван" and "Iván", and "Иван" finds
 * "Ivan". Cyrillic follows Bulgaria's official transliteration; letters of other Cyrillic alphabets
 * get a common Latin form.
 *
 * <p>Stored search keys and sort names depend on these rules: when they change, a changeset has to
 * compute the stored values again.
 */
public final class SearchText {

    /**
     * {@link #fold} gives at most this many characters per character of the text, so a column for a
     * folded text holds this many times the text's length. Cyrillic letters become up to three
     * Latin ones ({@code щ} is {@code sht}); a longer result, which only rare compatibility
     * characters make, is cut.
     */
    public static final int FOLD_MAX_GROWTH = 3;

    /** The longest search, in characters, without the spaces around it. */
    public static final int MAX_SEARCH_LENGTH = 100;

    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    /**
     * Letters that lose more than their accents. Lower case only: the text is lowered first.
     * Letters whose accents decomposition removes, such as {@code й}, are here too, because the
     * plain letter has another Latin form.
     */
    private static final Map<Integer, String> LATIN =
            Map.ofEntries(
                    // Bulgarian
                    Map.entry((int) 'а', "a"),
                    Map.entry((int) 'б', "b"),
                    Map.entry((int) 'в', "v"),
                    Map.entry((int) 'г', "g"),
                    Map.entry((int) 'д', "d"),
                    Map.entry((int) 'е', "e"),
                    Map.entry((int) 'ж', "zh"),
                    Map.entry((int) 'з', "z"),
                    Map.entry((int) 'и', "i"),
                    Map.entry((int) 'й', "y"),
                    Map.entry((int) 'к', "k"),
                    Map.entry((int) 'л', "l"),
                    Map.entry((int) 'м', "m"),
                    Map.entry((int) 'н', "n"),
                    Map.entry((int) 'о', "o"),
                    Map.entry((int) 'п', "p"),
                    Map.entry((int) 'р', "r"),
                    Map.entry((int) 'с', "s"),
                    Map.entry((int) 'т', "t"),
                    Map.entry((int) 'у', "u"),
                    Map.entry((int) 'ф', "f"),
                    Map.entry((int) 'х', "h"),
                    Map.entry((int) 'ц', "ts"),
                    Map.entry((int) 'ч', "ch"),
                    Map.entry((int) 'ш', "sh"),
                    Map.entry((int) 'щ', "sht"),
                    Map.entry((int) 'ъ', "a"),
                    Map.entry((int) 'ь', "y"),
                    Map.entry((int) 'ю', "yu"),
                    Map.entry((int) 'я', "ya"),
                    // Other Cyrillic alphabets
                    Map.entry((int) 'ё', "e"),
                    Map.entry((int) 'ы', "y"),
                    Map.entry((int) 'э', "e"),
                    Map.entry((int) 'є', "ye"),
                    Map.entry((int) 'і', "i"),
                    Map.entry((int) 'ї', "yi"),
                    Map.entry((int) 'ґ', "g"),
                    Map.entry((int) 'ў', "u"),
                    Map.entry((int) 'ђ', "dj"),
                    Map.entry((int) 'ѓ', "gj"),
                    Map.entry((int) 'ѕ', "dz"),
                    Map.entry((int) 'ј', "j"),
                    Map.entry((int) 'љ', "lj"),
                    Map.entry((int) 'њ', "nj"),
                    Map.entry((int) 'ћ', "c"),
                    Map.entry((int) 'ќ', "kj"),
                    Map.entry((int) 'џ', "dz"),
                    // Latin letters without a decomposition
                    Map.entry((int) 'æ', "ae"),
                    Map.entry((int) 'đ', "d"),
                    Map.entry((int) 'ħ', "h"),
                    Map.entry((int) 'ı', "i"),
                    Map.entry((int) 'ł', "l"),
                    Map.entry((int) 'ø', "o"),
                    Map.entry((int) 'œ', "oe"),
                    Map.entry((int) 'ß', "ss"),
                    Map.entry((int) 'þ', "th"));

    private SearchText() {}

    /**
     * The text in lower case, in Latin letters without accents, with single spaces; at most {@link
     * #FOLD_MAX_GROWTH} times as long as the text.
     */
    public static String fold(final String text) {
        final StringBuilder latin = new StringBuilder(text.length());
        // Composed first, so a letter and its accent typed apart are one letter for the map.
        Normalizer.normalize(text, Normalizer.Form.NFC)
                .toLowerCase(Locale.ROOT)
                .codePoints()
                .forEach(c ->
                        latin.append(
                                Objects.requireNonNullElseGet(
                                        LATIN.get(c), () -> Character.toString(c))));
        return cut(
                        WHITESPACE.matcher(withoutMarks(latin)).replaceAll(" "),
                        FOLD_MAX_GROWTH * text.length())
                .strip();
    }

    /**
     * The text in lower case, with Latin letters without accents and Cyrillic letters kept, for
     * sorting. Compared as plain text, as SQLite does, Latin letters come first, in the order of
     * their base letters, and Cyrillic letters follow in alphabetical order. Never longer than the
     * text, so it fits the text's column: letters such as {@code ß} sort as their first Latin
     * letter, and the rare characters that decompose into several are cut.
     */
    public static String sortable(final String text) {
        final StringBuilder sortable = new StringBuilder(text.length());
        Normalizer.normalize(text, Normalizer.Form.NFC)
                .toLowerCase(Locale.ROOT)
                .codePoints()
                .forEach(c -> {
                    if (Character.UnicodeScript.of(c) == Character.UnicodeScript.CYRILLIC) {
                        sortable.appendCodePoint(c);
                    } else {
                        // One letter for one: ß sorts as s, æ as a.
                        sortable.append(
                                withoutMarks(
                                        Objects.requireNonNullElseGet(
                                                        LATIN.get(c), () -> Character.toString(c))
                                                .substring(0, 1)));
                    }
                });
        return cut(sortable, text.length());
    }

    /**
     * The search key of a record: its folded values, separated by spaces. A {@link #terms term} has
     * no spaces, so it never matches across two values.
     */
    public static String key(final @Nullable String... values) {
        return Arrays.stream(values)
                .filter(Objects::nonNull)
                .map(SearchText::fold)
                .filter(value -> !value.isEmpty())
                .collect(Collectors.joining(" "));
    }

    /**
     * The folded words of a search, each once; none for a blank or missing search.
     *
     * @throws IllegalArgumentException if the search is longer than {@link #MAX_SEARCH_LENGTH}
     */
    public static List<String> terms(final @Nullable String search) {
        if (search == null) {
            return List.of();
        }
        if (search.strip().length() > MAX_SEARCH_LENGTH) {
            throw new IllegalArgumentException(
                    "A search must be at most %d characters".formatted(MAX_SEARCH_LENGTH));
        }
        final String folded = fold(search);
        return folded.isEmpty() ? List.of() : Arrays.stream(folded.split(" ")).distinct().toList();
    }

    /** The text, cut to at most the length, without splitting a character in two. */
    private static String cut(final CharSequence text, final int length) {
        if (text.length() <= length) {
            return text.toString();
        }
        final int end = Character.isHighSurrogate(text.charAt(length - 1)) ? length - 1 : length;
        return text.subSequence(0, end).toString();
    }

    private static String withoutMarks(final CharSequence text) {
        return MARKS.matcher(Normalizer.normalize(text, Normalizer.Form.NFKD)).replaceAll("");
    }
}
