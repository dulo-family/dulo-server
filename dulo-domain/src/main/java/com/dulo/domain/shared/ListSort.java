package com.dulo.domain.shared;

/**
 * What a list is sorted by: one constant of the list's own sort enum. Items with the same value are
 * sorted by id, in the same order.
 */
public interface ListSort {

    /** Stable external name, such as {@code last-sign-in}, used in the API and in cursors. */
    String key();
}
