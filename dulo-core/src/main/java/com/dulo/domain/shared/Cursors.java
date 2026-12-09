package com.dulo.domain.shared;

import org.jspecify.annotations.Nullable;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Encodes the position after the last item of a page as an opaque cursor. Clients pass it back
 * unchanged, so its format may change between releases; an old cursor then fails as invalid.
 */
public final class Cursors {

    private static final String SEPARATOR = ",";

    private Cursors() {}

    /** A cursor holding the values, in order. */
    public static String encode(final String... values) {
        final String joined =
                Arrays.stream(values)
                        .map(value -> URLEncoder.encode(value, StandardCharsets.UTF_8))
                        .collect(Collectors.joining(SEPARATOR));
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(joined.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * The values of a cursor from {@link #encode}.
     *
     * @param count how many values the cursor must hold
     * @return the values, or null when there is no cursor
     * @throws IllegalArgumentException if the cursor is not one of ours
     */
    public static @Nullable List<String> decode(final @Nullable String cursor, final int count) {
        if (cursor == null || cursor.isEmpty()) {
            return null;
        }
        try {
            final String joined =
                    new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            final List<String> values =
                    Arrays.stream(joined.split(SEPARATOR, -1))
                            .map(value -> URLDecoder.decode(value, StandardCharsets.UTF_8))
                            .toList();
            if (values.size() != count) {
                throw invalid();
            }
            return values;
        } catch (final IllegalArgumentException _) {
            throw invalid();
        }
    }

    /**
     * The single number a cursor from {@link #encode} holds.
     *
     * @return the number, or null when there is no cursor
     * @throws IllegalArgumentException if the cursor is not one of ours
     */
    public static @Nullable Long decodeLong(final @Nullable String cursor) {
        final List<String> values = decode(cursor, 1);
        if (values == null) {
            return null;
        }
        try {
            return Long.parseLong(values.getFirst());
        } catch (final NumberFormatException _) {
            throw invalid();
        }
    }

    /**
     * The position a cursor from {@link #page} holds.
     *
     * @param list how the list is read, such as its sort and order, as {@link #page} got it. A
     *     cursor of a list read another way is invalid: its position means nothing here.
     * @return the position, or null when there is no cursor
     * @throws IllegalArgumentException if the cursor is not one of ours, or of another list
     */
    public static @Nullable PagePosition decodePosition(
            final @Nullable String cursor, final String... list) {
        final List<String> values = decode(cursor, list.length + 2);
        if (values == null) {
            return null;
        }
        if (!values.subList(0, list.length).equals(List.of(list))) {
            throw invalid();
        }
        try {
            return new PagePosition(
                    values.get(list.length), UUID.fromString(values.get(list.length + 1)));
        } catch (final IllegalArgumentException _) {
            throw invalid();
        }
    }

    /**
     * A page of items sorted by text and id.
     *
     * @param found the items, read with one more than the limit, which tells whether there is a
     *     next page
     * @param total how many items the list holds on all its pages
     * @param position where an item lies in the sort order
     * @param list how the list is read, such as its sort and order; the cursor holds it, so that
     *     {@link #decodePosition} rejects it for a list read another way
     */
    public static <T> CursorPage<T> page(
            final List<T> found,
            final int limit,
            final long total,
            final Function<T, PagePosition> position,
            final String... list) {
        if (found.size() <= limit) {
            return new CursorPage<>(found, null, total);
        }
        final List<T> page = found.subList(0, limit);
        final PagePosition last = position.apply(page.getLast());
        final List<String> values = new ArrayList<>(List.of(list));
        values.add(last.sortKey());
        values.add(last.id().toString());
        return new CursorPage<>(page, encode(values.toArray(String[]::new)), total);
    }

    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("Invalid cursor; start again from the first page");
    }
}
