package com.dulo.adapter.rest.openapi;

import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverter;
import io.swagger.v3.core.converter.ModelConverterContext;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.oas.models.media.Schema;

import org.jspecify.annotations.Nullable;
import org.springframework.http.ProblemDetail;

import java.util.Iterator;

/**
 * Leaves the {@code properties} object out of the {@link ProblemDetail} schema. Spring writes a
 * problem's extra properties as members of the problem itself, not in a nested object.
 */
final class ProblemDetailConverter implements ModelConverter {

    /** The bean property that holds the extra properties. */
    private static final String PROPERTIES = "properties";

    @Override
    public @Nullable Schema<?> resolve(
            final AnnotatedType type,
            final ModelConverterContext context,
            final Iterator<ModelConverter> chain) {
        if (!chain.hasNext()) {
            return null;
        }
        final Schema<?> schema = chain.next().resolve(type, context, chain);
        if (Json.mapper().constructType(type.getType()).getRawClass() != ProblemDetail.class) {
            return schema;
        }
        final Schema<?> model = RequiredRecordComponentsConverter.definition(schema, context);
        if (model != null && model.getProperties() != null) {
            model.getProperties().remove(PROPERTIES);
        }
        return schema;
    }
}
