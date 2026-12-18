package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Strongly-typed configuration properties for the MFA template.
 *
 * <p>All values are bound from the {@code mfe-adapter.*} namespace in
 * {@code application.yml} / environment variables.  Each MFA instance
 * overrides the relevant properties for its specific deployment.
 */
@ConfigurationProperties(prefix = "mfe-adapter")
public class MfeAdapterProperties {

    private Session session = new Session();
    private ApiGateway apiGateway = new ApiGateway();
    private Login login = new Login();
    private AuthorizationService authorizationService = new AuthorizationService();
    private Microservice microservice = new Microservice();
    private Versioning versioning = new Versioning();
    private Routing routing = new Routing();
    private Mtls mtls = new Mtls();
    private Security security = new Security();

    // -----------------------------------------------------------------
    // Getters / setters
    // -----------------------------------------------------------------

    public Session getSession() { return session; }
    public void setSession(Session session) { this.session = session; }

    public ApiGateway getApiGateway() { return apiGateway; }
    public void setApiGateway(ApiGateway apiGateway) { this.apiGateway = apiGateway; }

    public Login getLogin() { return login; }
    public void setLogin(Login login) { this.login = login; }

    public AuthorizationService getAuthorizationService() { return authorizationService; }
    public void setAuthorizationService(AuthorizationService authorizationService) { this.authorizationService = authorizationService; }

    public Microservice getMicroservice() { return microservice; }
    public void setMicroservice(Microservice microservice) { this.microservice = microservice; }

    public Versioning getVersioning() { return versioning; }
    public void setVersioning(Versioning versioning) { this.versioning = versioning; }

    public Routing getRouting() { return routing; }
    public void setRouting(Routing routing) { this.routing = routing; }

    public Mtls getMtls() { return mtls; }
    public void setMtls(Mtls mtls) { this.mtls = mtls; }

    public Security getSecurity() { return security; }
    public void setSecurity(Security security) { this.security = security; }

    // -----------------------------------------------------------------
    // Nested configuration classes
    // -----------------------------------------------------------------

    /**
     * The switches of the security capabilities, {@code mfe-adapter.security.*}.
     * Every capability is off unless switched on; its settings stay in their own
     * sections ({@code session}, {@code login}, {@code authorization-service},
     * {@code api-gateway}, {@code mtls}).
     * A capability whose prerequisite is off stops the application at startup.
     */
    public static class Security {
        /** Login with OpenID Connect, and the {@code /auth/**} endpoints; requires {@link #session}. */
        private Capability login = new Capability();
        /** Sessions: every proxied request needs a valid session. */
        private Capability session = new Capability();
        /** The exchange of the user token for an inner token; requires {@link #session}. */
        private Capability tokenExchange = new Capability();
        /** The user's token relayed to the microservice: {@link TokenRelay#getToken()}. */
        private TokenRelay tokenRelay = new TokenRelay();
        /** Proof that a request comes through the API Gateway. */
        private Capability gatewayTrust = new Capability();
        /** mTLS on the framework's outbound clients, with the stores under {@code mfe-adapter.mtls}. */
        private Capability mtls = new Capability();

        public Capability getLogin() { return login; }
        public void setLogin(Capability login) { this.login = login; }
        public Capability getSession() { return session; }
        public void setSession(Capability session) { this.session = session; }
        public Capability getTokenExchange() { return tokenExchange; }
        public void setTokenExchange(Capability tokenExchange) { this.tokenExchange = tokenExchange; }
        public TokenRelay getTokenRelay() { return tokenRelay; }
        public void setTokenRelay(TokenRelay tokenRelay) { this.tokenRelay = tokenRelay; }
        public Capability getGatewayTrust() { return gatewayTrust; }
        public void setGatewayTrust(Capability gatewayTrust) { this.gatewayTrust = gatewayTrust; }
        public Capability getMtls() { return mtls; }
        public void setMtls(Capability mtls) { this.mtls = mtls; }
    }

    /** The switch of one security capability. */
    public static class Capability {
        /** Whether the capability is on. Defaults to {@code false}. */
        private boolean enabled = false;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
    }

    /** The switch of the token relay, and which token it relays. */
    public static class TokenRelay extends Capability {

        /** A token that the microservice can get. */
        public enum Token {
            /** The inner token of the Authorization Service; requires {@link Security#tokenExchange}. */
            INNER,
            /** The user token itself, when it already holds all roles; requires {@link Security#session}. */
            USER
        }

        /** The token that the microservice gets. Defaults to {@code inner}. */
        private Token token = Token.INNER;

        public Token getToken() { return token; }
        public void setToken(Token token) { this.token = token; }
    }

    /**
     * The session setting that Spring has no property for.
     * The cookie is configured with {@code server.servlet.session.cookie.*}, the idle
     * timeout with {@code spring.session.timeout}.
     */
    public static class Session {
        /** How long after the login a session ends, however active the user is. */
        private Duration maxLifetime = Duration.ofHours(8);

        public Duration getMaxLifetime() { return maxLifetime; }
        public void setMaxLifetime(Duration maxLifetime) { this.maxLifetime = maxLifetime; }
    }

    public static class ApiGateway {
        /**
         * Common names of the TLS client certificates of the trusted API Gateways.
         * Required when gateway trust is on with the default verifier.
         */
        private java.util.List<String> trustedSubjects = java.util.List.of();
        /** Header name added by the API Gateway after successful API-key validation. */
        private String validatedHeader = "X-API-Key-Validated";
        /** Expected value of the validated header. */
        private String validatedValue = "true";
        /** Header name carrying the granted API-key scope (e.g. {@code X-API-Key-Scope}). */
        private String scopeHeader = "X-API-Key-Scope";
        /** Whether to forward the resolved scope header to the downstream microservice. */
        private boolean forwardScope = true;

        public java.util.List<String> getTrustedSubjects() { return trustedSubjects; }
        public void setTrustedSubjects(java.util.List<String> trustedSubjects) { this.trustedSubjects = trustedSubjects; }
        public String getValidatedHeader() { return validatedHeader; }
        public void setValidatedHeader(String validatedHeader) { this.validatedHeader = validatedHeader; }
        public String getValidatedValue() { return validatedValue; }
        public void setValidatedValue(String validatedValue) { this.validatedValue = validatedValue; }
        public String getScopeHeader() { return scopeHeader; }
        public void setScopeHeader(String scopeHeader) { this.scopeHeader = scopeHeader; }
        public boolean isForwardScope() { return forwardScope; }
        public void setForwardScope(boolean forwardScope) { this.forwardScope = forwardScope; }
    }

    /**
     * The page a user goes to after the login.
     * The login's client is configured with {@code spring.security.oauth2.client.*}.
     */
    public static class Login {
        /** Page for a login that asks for none with {@code redirect_uri}: a path or an http(s) address. */
        private String defaultRedirectUri = "/";
        /**
         * Pages that a login may ask for, next to the default page: path patterns such as
         * {@code /persons/**}, or http(s) addresses with one, such as {@code https://mfe.example.com/persons/**}.
         */
        private List<String> allowedRedirectUris = List.of();

        public String getDefaultRedirectUri() { return defaultRedirectUri; }
        public void setDefaultRedirectUri(String defaultRedirectUri) { this.defaultRedirectUri = defaultRedirectUri; }
        public List<String> getAllowedRedirectUris() { return allowedRedirectUris; }
        public void setAllowedRedirectUris(List<String> allowedRedirectUris) { this.allowedRedirectUris = allowedRedirectUris; }
    }

    public static class AuthorizationService {
        /**
         * The service that the inner token is for (RFC 8693, {@code audience}), when the
         * Authorization Service wants to know.
         */
        private String audience;

        public String getAudience() { return audience; }
        public void setAudience(String audience) { this.audience = audience; }
    }

    public static class Microservice {
        private String baseUrl;
        private String contextPath = "/api";
        private Capability circuitBreaker = new Capability();

        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
        public String getContextPath() { return contextPath; }
        public void setContextPath(String contextPath) { this.contextPath = contextPath; }
        public Capability getCircuitBreaker() { return circuitBreaker; }
        public void setCircuitBreaker(Capability circuitBreaker) { this.circuitBreaker = circuitBreaker; }
    }

    public static class Versioning {
        /**
         * Header from which the API version is read when
         * {@link com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.strategy.HeaderVersionExtractionStrategy}
         * is configured.
         */
        private String versionHeader = "X-API-Version";

        /**
         * Names of the frontend channels, such as {@code web} and {@code mobile}, that can
         * follow the version in the path when
         * {@link com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.strategy.PathVersionExtractionStrategy}
         * is configured.
         * A segment that isn't listed here is a part of the resource's path.
         */
        private java.util.List<String> channels = java.util.List.of();

        public String getVersionHeader() { return versionHeader; }
        public void setVersionHeader(String versionHeader) { this.versionHeader = versionHeader; }
        public java.util.List<String> getChannels() { return channels; }
        public void setChannels(java.util.List<String> channels) { this.channels = channels; }
    }

    public static class Routing {
        /**
         * When {@code true}, the version prefix ({@code /v{n}/}) and optional
         * channel segment are stripped from the path before forwarding.
         * Used by {@link com.arc_e_tect.book.sedr.mfeadapter.domain.spi.PrefixStrippingRoutingStrategy}.
         */
        private boolean stripPrefix = false;

        /**
         * Static path mappings: keys are incoming path prefixes, values are
         * the replacement prefixes to use when forwarding.
         * Used by {@link com.arc_e_tect.book.sedr.mfeadapter.domain.spi.PathMappingRoutingStrategy}.
         */
        private java.util.Map<String, String> pathMappings = new java.util.LinkedHashMap<>();

        public boolean isStripPrefix() { return stripPrefix; }
        public void setStripPrefix(boolean stripPrefix) { this.stripPrefix = stripPrefix; }
        public java.util.Map<String, String> getPathMappings() { return pathMappings; }
        public void setPathMappings(java.util.Map<String, String> pathMappings) { this.pathMappings = pathMappings; }
    }

    public static class Mtls {
        private String keyStore;
        private String keyStorePassword;
        private String keyStoreType = "PKCS12";
        private String trustStore;
        private String trustStorePassword;
        private String trustStoreType = "PKCS12";

        public String getKeyStore() { return keyStore; }
        public void setKeyStore(String keyStore) { this.keyStore = keyStore; }
        public String getKeyStorePassword() { return keyStorePassword; }
        public void setKeyStorePassword(String keyStorePassword) { this.keyStorePassword = keyStorePassword; }
        public String getKeyStoreType() { return keyStoreType; }
        public void setKeyStoreType(String keyStoreType) { this.keyStoreType = keyStoreType; }
        public String getTrustStore() { return trustStore; }
        public void setTrustStore(String trustStore) { this.trustStore = trustStore; }
        public String getTrustStorePassword() { return trustStorePassword; }
        public void setTrustStorePassword(String trustStorePassword) { this.trustStorePassword = trustStorePassword; }
        public String getTrustStoreType() { return trustStoreType; }
        public void setTrustStoreType(String trustStoreType) { this.trustStoreType = trustStoreType; }
    }
}
