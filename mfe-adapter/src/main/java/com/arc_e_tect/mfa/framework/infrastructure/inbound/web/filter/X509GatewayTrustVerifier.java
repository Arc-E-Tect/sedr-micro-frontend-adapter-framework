package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.filter;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ApiKeyScope;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.MfeAdapterProperties;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.source.InvalidConfigurationPropertyValueException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.preauth.x509.SubjectX500PrincipalExtractor;
import org.springframework.security.web.authentication.preauth.x509.X509PrincipalExtractor;

import java.security.cert.X509Certificate;
import java.util.Optional;
import java.util.Set;

/**
 * The default {@link GatewayTrustVerifier}: trusts the headers of the API Gateway
 * (AG) only on a request that the AG itself sent, proven by its TLS client
 * certificate (mTLS).
 *
 * <p>A request is trusted when all of these hold:
 * <ol>
 *   <li>The client certificate's common name is one of
 *       {@code mfe-adapter.api-gateway.trusted-subjects}.</li>
 *   <li>The AG has validated the API key: the validated header has the expected value.</li>
 *   <li>The scope header names a known {@link ApiKeyScope}. A missing or unknown
 *       scope is a misconfigured gateway and is rejected, never defaulted.</li>
 * </ol>
 *
 * <p>The servlet container checks the certificate against the server's trust store
 * during the TLS handshake, so the server must ask for one:
 * {@code server.ssl.client-auth} is {@code need}, or {@code want}.
 * Without a certificate every request is rejected.
 *
 * <p>The AG is the caller, not the user: it does not become the request's
 * {@link org.springframework.security.core.Authentication}, which is the user
 * of the MFA session.
 *
 * <pre>{@code
 * mfe-adapter:
 *   api-gateway:
 *     trusted-subjects: [api-gateway]          # common names of the AG's client certificates
 *     validated-header: X-API-Key-Validated    # header set by the AG
 *     validated-value:  "true"                 # expected value
 *     scope-header:     X-API-Key-Scope        # scope header set by the AG
 * }</pre>
 *
 * @see GatewayTrustVerifier
 * @see MfeAdapterProperties.ApiGateway
 */
public class X509GatewayTrustVerifier implements GatewayTrustVerifier {

    /** The request attribute in which the servlet container passes the client's certificate chain. */
    private static final String CERTIFICATE_ATTRIBUTE = "jakarta.servlet.request.X509Certificate";

    private static final Logger log = LoggerFactory.getLogger(X509GatewayTrustVerifier.class);

    private final MfeAdapterProperties.ApiGateway apiGateway;
    private final Set<String> trustedSubjects;
    private final X509PrincipalExtractor commonName = new SubjectX500PrincipalExtractor();

    /**
     * @param mfeAdapterProperties the framework's configuration
     * @throws InvalidConfigurationPropertyValueException when no trusted gateway subject is configured
     */
    public X509GatewayTrustVerifier(MfeAdapterProperties mfeAdapterProperties) {
        this.apiGateway = mfeAdapterProperties.getApiGateway();
        this.trustedSubjects = Set.copyOf(apiGateway.getTrustedSubjects());
        if (trustedSubjects.isEmpty()) {
            throw new InvalidConfigurationPropertyValueException("mfe-adapter.api-gateway.trusted-subjects", null,
                    "gateway trust needs the common name of at least one API Gateway client certificate");
        }
    }

    @Override
    public Optional<ApiKeyScope> verify(HttpServletRequest request) {
        if (!isFromTrustedGateway(request)) {
            log.warn("Rejected request to '{}': no client certificate of a trusted API Gateway",
                    request.getRequestURI());
            return Optional.empty();
        }
        if (!apiGateway.getValidatedValue().equalsIgnoreCase(request.getHeader(apiGateway.getValidatedHeader()))) {
            log.warn("Rejected request to '{}': missing or invalid API-key validation header",
                    request.getRequestURI());
            return Optional.empty();
        }
        ApiKeyScope scope = ApiKeyScope.fromHeaderValue(request.getHeader(apiGateway.getScopeHeader()));
        if (scope == null) {
            log.warn("Rejected request to '{}': missing or unknown API-key scope", request.getRequestURI());
        }
        return Optional.ofNullable(scope);
    }

    private boolean isFromTrustedGateway(HttpServletRequest request) {
        X509Certificate[] chain = (X509Certificate[]) request.getAttribute(CERTIFICATE_ATTRIBUTE);
        if (chain == null || chain.length == 0) {
            return false;
        }
        try {
            // The first certificate is the client's own; the others are its issuers
            return trustedSubjects.contains(String.valueOf(commonName.extractPrincipal(chain[0])));
        } catch (AuthenticationException e) {
            log.debug("The client certificate has no common name", e);
            return false;
        }
    }
}
