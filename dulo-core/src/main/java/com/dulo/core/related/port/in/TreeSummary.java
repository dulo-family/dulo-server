package com.dulo.core.related.port.in;

import com.dulo.domain.tree.TreeId;

import java.util.Objects;

/** The family tree, by name only. */
public record TreeSummary(TreeId id, String name) {

    public TreeSummary {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
    }
}
