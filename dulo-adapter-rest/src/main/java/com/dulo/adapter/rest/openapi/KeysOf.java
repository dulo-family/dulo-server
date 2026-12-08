package com.dulo.adapter.rest.openapi;

import com.dulo.domain.shared.Keys;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The string holds the key of one of the enum's constants, as {@link Keys#key} makes it. The
 * OpenAPI document lists the keys as the allowed values, so they follow the enum.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.RECORD_COMPONENT, ElementType.PARAMETER})
public @interface KeysOf {

    Class<? extends Enum<?>> value();
}
