package com.arc_e_tect.book.sedr.mfeadapter.domain.spi;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;
import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ValidationResult;

/**
 * SPI – validates a {@link ProxiedRequest} before it is forwarded to the
 * associated microservice.
 *
 * <p>Implement this interface and register the implementation as a Spring
 * bean to check that a request matches the contract between the MFE and
 * this MFA before it is forwarded, for example:
 * <ul>
 *   <li>the request body is well-formed and matches the expected schema;</li>
 *   <li>required fields, headers or query parameters are present;</li>
 *   <li>values have the expected syntax, such as a date or an identifier
 *       format.</li>
 * </ul>
 *
 * <p>A validator checks the shape of a request, not its meaning.
 * Business rules, such as whether a referenced entity exists or whether an
 * operation is allowed in the current state, belong to the microservice:
 * the MFA applies no domain logic (whitepaper, section 5.4).
 *
 * <p>Multiple validators may coexist; all applicable validators are executed
 * and their results are aggregated before any forwarding takes place.
 * The framework provides a permissive no-op validator when no bean is found.
 */
public interface RequestValidator {

    /**
     * Validate the request.
     *
     * @param request the request to validate
     * @return a {@link ValidationResult} describing whether the request is valid
     */
    ValidationResult validate(ProxiedRequest request);

    /**
     * Guards whether this validator applies to the given request.
     *
     * @param request the request to test
     * @return {@code true} when this validator should run
     */
    default boolean supports(ProxiedRequest request) {
        return true;
    }
}
