package com.dulo.domain.place;

import com.dulo.domain.shared.SearchText;
import com.dulo.domain.shared.Texts;

import org.jspecify.annotations.Nullable;

import java.util.Objects;

/**
 * A place where things happened, such as a village, a parish or a cemetery.
 *
 * @param customType what kind of place it is, for the type {@link PlaceType#OTHER} only, such as a
 *     historical district that no type covers
 * @param coordinates where it is, if known
 * @param enclosedBy the larger place it lies in, such as the county of a village
 * @param version optimistic-locking version, 0 for a place that has not been stored yet
 */
public record Place(
        PlaceId id,
        String name,
        PlaceType type,
        @Nullable String customType,
        @Nullable Coordinates coordinates,
        @Nullable PlaceId enclosedBy,
        long version) {

    public static final int NAME_MAX_LENGTH = 200;
    public static final int CUSTOM_TYPE_MAX_LENGTH = 100;

    public Place {
        Objects.requireNonNull(id, "id");
        name = Texts.required(name, NAME_MAX_LENGTH, "The place name");
        Objects.requireNonNull(type, "type");
        customType = Texts.optional(customType, CUSTOM_TYPE_MAX_LENGTH, "The custom type");
        if (customType != null && type != PlaceType.OTHER) {
            throw new IllegalArgumentException("Only other places can have a custom type");
        }
        if (id.equals(enclosedBy)) {
            throw new IllegalArgumentException("A place can't lie in itself");
        }
        if (version < 0) {
            throw new IllegalArgumentException("version must not be negative");
        }
    }

    /** A new place, not stored yet. */
    public static Place create(
            final String name,
            final PlaceType type,
            final @Nullable String customType,
            final @Nullable Coordinates coordinates,
            final @Nullable PlaceId enclosedBy) {
        return new Place(PlaceId.newId(), name, type, customType, coordinates, enclosedBy, 0);
    }

    /** The text places are sorted by: the name made {@link SearchText#sortable sortable}. */
    public String sortName() {
        return SearchText.sortable(name);
    }

    /** The name {@link SearchText#key folded} for searching. */
    public String searchKey() {
        return SearchText.key(name);
    }

    /** The place, lying in another one. */
    public Place enclosedIn(final PlaceId enclosing) {
        return new Place(id, name, type, customType, coordinates, enclosing, version);
    }

    /** The place, no longer lying in another one. */
    public Place withoutEnclosure() {
        return new Place(id, name, type, customType, coordinates, null, version);
    }
}
