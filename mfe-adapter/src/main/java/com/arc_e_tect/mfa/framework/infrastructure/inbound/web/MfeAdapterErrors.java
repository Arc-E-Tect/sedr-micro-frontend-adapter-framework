package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a controller of the MFA's own, next to {@code @RestController}, whose failures the
 * {@link MfeAdapterExceptionHandler} answers with the framework's RFC 9457 problem details,
 * as it does for the framework's own controllers.
 *
 * <p>Meant for a controller that forwards with the {@link MfeAdapterProxy}, so that its answers
 * are those of the catch-all proxy; the MFA's other controllers keep their own error handling.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface MfeAdapterErrors {
}
