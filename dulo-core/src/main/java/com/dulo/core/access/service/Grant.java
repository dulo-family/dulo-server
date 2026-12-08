package com.dulo.core.access.service;

import com.dulo.domain.feature.Feature;
import com.dulo.domain.user.Actor;

import java.util.Objects;
import java.util.Set;

/**
 * A passed access check: who the caller is, and every feature they may view right now.
 *
 * @param viewable the enabled features the caller may view: all of them for root
 */
public record Grant(Actor actor, Set<Feature> viewable) {

    public Grant {
        Objects.requireNonNull(actor, "actor");
        viewable = Set.copyOf(viewable);
    }
}
