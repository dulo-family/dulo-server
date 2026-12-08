package com.dulo.adapter.rest.error;

import com.dulo.adapter.rest.audit.ChangeEventResponse.LinkResponse;
import com.dulo.adapter.rest.related.RelatedResponse;

import io.swagger.v3.oas.annotations.media.Schema;

import org.jspecify.annotations.Nullable;

import java.net.URI;
import java.util.List;

/**
 * The schema of the problems about links between records, {@code has-links} and {@code
 * restore-conflict}, for the OpenAPI document. They are {@link
 * org.springframework.http.ProblemDetail}s with the members {@value #LINKS} and {@value #RELATED}.
 */
@Schema(
        name = "LinksProblem",
        description =
                "A problem about links between records: `urn:dulo:problem:has-links` or"
                        + " `urn:dulo:problem:restore-conflict`.")
public record LinksProblem(
        URI type,
        String title,
        int status,
        @Nullable String detail,
        @Nullable URI instance,
        @Schema(description = "The links: the other record and the field.")
                List<LinkResponse> links,
        @Schema(description = "Summaries of the records the links name.") RelatedResponse related) {

    /** The member that lists the links. */
    public static final String LINKS = "links";

    /** The member with the summaries of the records the links name. */
    public static final String RELATED = "related";
}
