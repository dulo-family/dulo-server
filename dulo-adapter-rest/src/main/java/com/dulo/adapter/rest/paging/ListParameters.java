package com.dulo.adapter.rest.paging;

import com.dulo.core.shared.port.in.PageRequest;
import com.dulo.domain.shared.Keys;
import com.dulo.domain.shared.ListSort;
import com.dulo.domain.shared.SearchText;
import com.dulo.domain.shared.SortOrder;

import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.function.Function;

/**
 * The query parameters every list shares: {@code sort}, {@code order}, {@code after} and {@code
 * limit}, with their OpenAPI descriptions, and the filters' keys.
 */
public final class ListParameters {

    /** The OpenAPI description of the {@code order} parameter of a list that is A to Z first. */
    public static final String ORDER_DESCRIPTION =
            "`asc` (the default): A to Z, oldest first. `desc`: the other way.";

    /** The OpenAPI description of the {@code after} parameter of a sorted list. */
    public static final String AFTER_DESCRIPTION =
            PageResponse.AFTER_DESCRIPTION + " It must come from the same sort and order.";

    /** The OpenAPI description of a {@code q} search parameter, after what it looks in. */
    public static final String SEARCH_DESCRIPTION =
            " Case and accents don't count, and Cyrillic and Latin letters match each other:"
                    + " `ivan` finds `Иван` and `Iván`. At most "
                    + SearchText.MAX_SEARCH_LENGTH
                    + " characters.";

    private ListParameters() {}

    /**
     * The page the parameters ask for, in a list with several sorts.
     *
     * @throws IllegalArgumentException for an unknown sort or order, an invalid cursor or limit
     */
    public static <S extends Enum<S> & ListSort> PageRequest<S> page(
            final Class<S> sorts,
            final String sort,
            final String order,
            final @Nullable String after,
            final int limit) {
        return page(known(sort, "sort", key -> Keys.fromKey(sorts, key)), order, after, limit);
    }

    /**
     * The page the parameters ask for, in a list with one sort.
     *
     * @throws IllegalArgumentException for an unknown order, an invalid cursor or limit
     */
    public static <S extends ListSort> PageRequest<S> page(
            final S sort, final String order, final @Nullable String after, final int limit) {
        return PageRequest.of(sort, known(order, "order", SortOrder::fromKey), after, limit);
    }

    /**
     * The value of a filter's key; null for a missing or empty one, which doesn't filter.
     *
     * @param name the parameter's name, for the error
     * @throws IllegalArgumentException for an unknown key
     */
    public static <T> @Nullable T filter(
            final @Nullable String key,
            final String name,
            final Function<String, Optional<T>> fromKey) {
        return Optional.ofNullable(key)
                .filter(k -> !k.isEmpty())
                .map(k -> known(k, name, fromKey))
                .orElse(null);
    }

    private static <T> T known(
            final String key, final String name, final Function<String, Optional<T>> fromKey) {
        return fromKey.apply(key)
                .orElseThrow(
                        () -> new IllegalArgumentException("Unknown %s '%s'".formatted(name, key)));
    }
}
