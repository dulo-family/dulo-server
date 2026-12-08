package com.dulo.adapter.rest.openapi;

import com.dulo.domain.shared.Keys;

import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverter;
import io.swagger.v3.core.converter.ModelConverterContext;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.oas.models.media.Schema;

import org.jspecify.annotations.Nullable;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;

/**
 * Lists the allowed values of the record components annotated with {@link KeysOf}: in the items of
 * a list, otherwise in the property itself.
 */
final class KeysOfConverter implements ModelConverter {

    /** The keys of the annotation's enum, in the order of its constants. */
    static List<String> keys(final KeysOf keysOf) {
        return Arrays.stream(keysOf.value().getEnumConstants()).map(Keys::key).toList();
    }

    /** Lists the keys as the values the schema allows: those of its items for a list. */
    @SuppressWarnings("unchecked")
    static void allow(final Schema<?> property, final List<String> keys) {
        final Schema<?> values = property.getItems() == null ? property : property.getItems();
        ((Schema<String>) values).setEnum(keys);
    }

    @Override
    public @Nullable Schema<?> resolve(
            final AnnotatedType type,
            final ModelConverterContext context,
            final Iterator<ModelConverter> chain) {
        if (!chain.hasNext()) {
            return null;
        }
        final Schema<?> schema = chain.next().resolve(type, context, chain);
        final Class<?> raw = Json.mapper().constructType(type.getType()).getRawClass();
        final Schema<?> model = RequiredRecordComponentsConverter.definition(schema, context);
        if (!raw.isRecord() || model == null || model.getProperties() == null) {
            return schema;
        }
        for (final RecordComponent component : raw.getRecordComponents()) {
            final KeysOf keysOf = component.getAnnotation(KeysOf.class);
            final Schema<?> property = model.getProperties().get(component.getName());
            if (keysOf != null && property != null) {
                allow(property, keys(keysOf));
            }
        }
        return schema;
    }
}
