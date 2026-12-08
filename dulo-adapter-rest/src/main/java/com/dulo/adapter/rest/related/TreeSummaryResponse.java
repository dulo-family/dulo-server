package com.dulo.adapter.rest.related;

import com.dulo.core.related.port.in.TreeSummary;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "TreeSummary", description = "The family tree, by name only.")
public record TreeSummaryResponse(String id, String name) {

    static TreeSummaryResponse from(final TreeSummary tree) {
        return new TreeSummaryResponse(tree.id().toString(), tree.name());
    }
}
