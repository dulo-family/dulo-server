package com.dulo.core.setup.port.in;

import com.dulo.domain.feature.Feature;

import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.Set;

/**
 * What the initial setup creates. The roles are built in, so the setup doesn't define them.
 *
 * @param treeName the family tree's name
 * @param treeDescription an optional description of the tree
 * @param enabledFeatures the features to switch on; features the configuration forces keep the
 *     forced state
 */
public record SetupCommand(
        String treeName, @Nullable String treeDescription, Set<Feature> enabledFeatures) {

    public SetupCommand {
        Objects.requireNonNull(treeName, "treeName");
        enabledFeatures = Set.copyOf(enabledFeatures);
    }
}
