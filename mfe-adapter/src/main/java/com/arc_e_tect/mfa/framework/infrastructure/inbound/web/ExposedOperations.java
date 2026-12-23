package com.arc_e_tect.mfa.framework.infrastructure.inbound.web;

import com.arc_e_tect.mfa.framework.infrastructure.config.MfeAdapterProperties;
import com.arc_e_tect.mfa.framework.domain.model.ApiKeyScope;
import com.arc_e_tect.mfa.framework.infrastructure.inbound.web.filter.GatewayTrustFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.source.InvalidConfigurationPropertyValueException;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.server.PathContainer;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;
import org.springframework.web.util.pattern.PatternParseException;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The operations of the MFE-facing API that the MFA forwards to the microservice, from
 * {@code mfe-adapter.exposed-operations}: an allow-list of HTTP methods and path patterns.
 *
 * <p>The path is the one the MFE calls, within the application, before the version is read
 * and the request is routed. The first operation that matches a request applies:
 * <ul>
 *   <li>no operation matches: {@code 404}, unless {@code pass-through} is on;</li>
 *   <li>the operation names scopes, and the API key that gateway trust verified has none of
 *       them: {@code 403}.</li>
 * </ul>
 * Without operations and without pass-through, the MFA forwards nothing.
 *
 * <p>With the login on, {@code /auth} and every path below it belong to the MFA's own endpoints,
 * which need neither a session nor gateway trust: a request there gets {@code 404}, whatever the
 * operations and pass-through say, and an operation there stops the MFA at startup.
 * The namespace ends at its segment: {@code /authorization} is an ordinary path.
 *
 * <p>Checked by the {@link MfeAdapterProxyController}, so it holds whatever security filter
 * chain the MFA has.
 */
public final class ExposedOperations {

    private static final Logger log = LoggerFactory.getLogger(ExposedOperations.class);
    private static final String PROPERTY = "mfe-adapter.exposed-operations.operations[%d].%s";
    private static final PathPattern AUTH_NAMESPACE = PathPatternParser.defaultInstance.parse("/auth/**");

    private final boolean passThrough;
    private final boolean loginEnabled;
    private final List<Operation> operations;

    private ExposedOperations(boolean passThrough, boolean loginEnabled, List<Operation> operations) {
        this.passThrough = passThrough;
        this.loginEnabled = loginEnabled;
        this.operations = operations;
    }

    /**
     * @param config       the configured operations
     * @param gatewayTrust whether gateway trust is on, which verifies the API key's scope
     * @param loginEnabled whether the login is on, which reserves {@code /auth} for the MFA's own endpoints
     * @throws InvalidConfigurationPropertyValueException for an operation without methods, with a
     *                                                    path that isn't a path pattern or that lies
     *                                                    in {@code /auth} while the login is on, or
     *                                                    with scopes while gateway trust is off
     */
    public static ExposedOperations of(MfeAdapterProperties.ExposedOperations config, boolean gatewayTrust,
                                       boolean loginEnabled) {
        List<Operation> operations = new ArrayList<>();
        List<MfeAdapterProperties.ExposedOperations.Operation> configured = config.getOperations();
        for (int i = 0; i < configured.size(); i++) {
            operations.add(Operation.of(i, configured.get(i), gatewayTrust, loginEnabled));
        }
        if (config.isPassThrough()) {
            log.warn("mfe-adapter.exposed-operations.pass-through=true: every request is forwarded to the "
                    + "microservice; a development aid, never for production");
        } else if (operations.isEmpty()) {
            log.warn("No operations under mfe-adapter.exposed-operations: every proxied request gets 404");
        }
        return new ExposedOperations(config.isPassThrough(), loginEnabled, List.copyOf(operations));
    }

    /**
     * @throws ErrorResponseException {@code 404} for an operation the MFA doesn't offer, also for
     *                                any request in {@code /auth} while the login is on, and
     *                                {@code 403} when the API key's scope isn't one the operation needs
     */
    public void check(HttpServletRequest request) {
        PathContainer path = PathContainer.parsePath(
                request.getRequestURI().substring(request.getContextPath().length()));
        if (loginEnabled && AUTH_NAMESPACE.matches(path)) {
            throw error(HttpStatus.NOT_FOUND, "The MFA does not offer this operation");
        }
        HttpMethod method = HttpMethod.valueOf(request.getMethod());
        for (Operation operation : operations) {
            if (operation.matches(method, path)) {
                operation.checkScope(request);
                return;
            }
        }
        if (!passThrough) {
            throw error(HttpStatus.NOT_FOUND, "The MFA does not offer this operation");
        }
    }

    private static ErrorResponseException error(HttpStatus status, String detail) {
        return new ErrorResponseException(status, ProblemDetail.forStatusAndDetail(status, detail), null);
    }

    private record Operation(Set<HttpMethod> methods, PathPattern pattern, Set<ApiKeyScope> scopes) {

        static Operation of(int index, MfeAdapterProperties.ExposedOperations.Operation config, boolean gatewayTrust,
                            boolean loginEnabled) {
            if (config.getMethods() == null || config.getMethods().isEmpty()) {
                throw new InvalidConfigurationPropertyValueException(PROPERTY.formatted(index, "methods"),
                        config.getMethods(), "an operation needs at least one HTTP method");
            }
            Set<ApiKeyScope> scopes = config.getScopes() == null ? Set.of() : Set.copyOf(config.getScopes());
            if (!scopes.isEmpty() && !gatewayTrust) {
                throw new InvalidConfigurationPropertyValueException(PROPERTY.formatted(index, "scopes"), scopes,
                        "a scope is verified only with mfe-adapter.security.gateway-trust.enabled=true");
            }
            return new Operation(Set.copyOf(config.getMethods()), pattern(index, config.getPath(), loginEnabled), scopes);
        }

        private static PathPattern pattern(int index, String path, boolean loginEnabled) {
            String property = PROPERTY.formatted(index, "path");
            if (path == null || !path.startsWith("/")) {
                throw new InvalidConfigurationPropertyValueException(property, path,
                        "a path pattern starts with /");
            }
            PathPattern pattern;
            try {
                pattern = PathPatternParser.defaultInstance.parse(path);
            } catch (PatternParseException e) {
                throw new InvalidConfigurationPropertyValueException(property, path,
                        "not a path pattern: " + e.getMessage());
            }
            // Read as a path, a pattern in /auth starts with the literal segment auth; one that starts
            // with a wildcard is left to the refusal in check
            if (loginEnabled && AUTH_NAMESPACE.matches(PathContainer.parsePath(path))) {
                throw new InvalidConfigurationPropertyValueException(property, path,
                        "/auth is reserved for the MFA's own endpoints while the login is on");
            }
            return pattern;
        }

        boolean matches(HttpMethod method, PathContainer path) {
            return methods.contains(method) && pattern.matches(path);
        }

        void checkScope(HttpServletRequest request) {
            if (scopes.isEmpty()) {
                return;
            }
            Object scope = request.getAttribute(GatewayTrustFilter.SCOPE_ATTRIBUTE);
            if (!(scope instanceof ApiKeyScope verified) || !scopes.contains(verified)) {
                throw error(HttpStatus.FORBIDDEN, "The API key's scope does not allow this request");
            }
        }
    }
}
