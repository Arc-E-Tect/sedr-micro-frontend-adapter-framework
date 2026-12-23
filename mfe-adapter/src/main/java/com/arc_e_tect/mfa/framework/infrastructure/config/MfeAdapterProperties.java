package com.arc_e_tect.mfa.framework.infrastructure.config;

import com.arc_e_tect.mfa.framework.domain.model.ApiKeyScope;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.http.HttpMethod;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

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
    private Security security = new Security();
    private ExposedOperations exposedOperations = new ExposedOperations();
    private Headers headers = new Headers();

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


    public Security getSecurity() { return security; }
    public void setSecurity(Security security) { this.security = security; }

    public ExposedOperations getExposedOperations() { return exposedOperations; }
    public void setExposedOperations(ExposedOperations exposedOperations) { this.exposedOperations = exposedOperations; }

    public Headers getHeaders() { return headers; }
    public void setHeaders(Headers headers) { this.headers = headers; }

    // -----------------------------------------------------------------
    // Nested configuration classes
    // -----------------------------------------------------------------

    /**
     * The switches of the security capabilities, {@code mfe-adapter.security.*}.
     * Every capability is off unless switched on; its settings stay in their own
     * sections ({@code session}, {@code login}, {@code authorization-service},
     * {@code api-gateway}), or in Spring Boot's properties.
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
        /** Mutual TLS required to the microservice, and to the Authorization Service with token exchange on; see {@code MutualTls}. */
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
        /** The logout at the identity provider too (OpenID Connect RP-Initiated Logout 1.0). */
        private ProviderLogout providerLogout = new ProviderLogout();
        /** The logout of the identity provider's users at the MFA (OpenID Connect Back-Channel Logout 1.0). */
        private Capability backChannelLogout = new Capability();

        public List<String> getAllowedRedirectUris() { return allowedRedirectUris; }
        public void setAllowedRedirectUris(List<String> allowedRedirectUris) { this.allowedRedirectUris = allowedRedirectUris; }
        public ProviderLogout getProviderLogout() { return providerLogout; }
        public void setProviderLogout(ProviderLogout providerLogout) { this.providerLogout = providerLogout; }
        public Capability getBackChannelLogout() { return backChannelLogout; }
        public void setBackChannelLogout(Capability backChannelLogout) { this.backChannelLogout = backChannelLogout; }
    }

    /**
     * The logout at the identity provider: after the MFA's own logout the browser goes to the
     * provider's {@code end_session_endpoint}, which ends the user's session there and sends the
     * browser on to the page after the logout.
     */
    public static class ProviderLogout {
        private boolean enabled;
        /**
         * The page after the logout ({@code post_logout_redirect_uri}): an absolute http(s) address,
         * registered at the identity provider.
         */
        private String postLogoutRedirectUri;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getPostLogoutRedirectUri() { return postLogoutRedirectUri; }
        public void setPostLogoutRedirectUri(String postLogoutRedirectUri) { this.postLogoutRedirectUri = postLogoutRedirectUri; }
    }

    public static class AuthorizationService {
        /**
         * The issuer that the inner token must name in its {@code iss}. Required with token exchange;
         * only compared, never used to discover anything.
         */
        private String issuer;
        /**
         * The service that the inner token is for: sent in the exchange (RFC 8693, {@code audience}),
         * and required in the inner token's {@code aud}. Required with token exchange.
         */
        private String audience;
        /**
         * The types ({@code typ}) that the inner token may have: by default only that of an access
         * token (RFC 9068). A token without a type never passes.
         */
        private List<String> tokenTypes = new ArrayList<>(List.of("at+jwt"));

        public String getIssuer() { return issuer; }
        public void setIssuer(String issuer) { this.issuer = issuer; }
        public String getAudience() { return audience; }
        public void setAudience(String audience) { this.audience = audience; }
        public List<String> getTokenTypes() { return tokenTypes; }
        public void setTokenTypes(List<String> tokenTypes) { this.tokenTypes = tokenTypes; }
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

    /**
     * The headers that cross the MFA besides those the header policy allows by default,
     * {@code mfe-adapter.headers.*}; see
     * {@link com.arc_e_tect.mfa.framework.infrastructure.headers.HeaderPolicy}.
     * A header that must never cross, such as {@code Cookie} or {@code Set-Cookie}, can't be
     * allowed: the MFA doesn't start.
     */
    public static class Headers {
        /** The MFE's request headers that reach the microservice. */
        private Allowed request = new Allowed();
        /** The microservice's response headers that reach the MFE. */
        private Allowed response = new Allowed();

        public Allowed getRequest() { return request; }
        public void setRequest(Allowed request) { this.request = request; }
        public Allowed getResponse() { return response; }
        public void setResponse(Allowed response) { this.response = response; }

        public static class Allowed {
            /** Names of the headers allowed besides the default ones; their case doesn't matter. */
            private java.util.List<String> allowed = java.util.List.of();

            public java.util.List<String> getAllowed() { return allowed; }
            public void setAllowed(java.util.List<String> allowed) { this.allowed = allowed; }
        }
    }

    public static class Versioning {
        /**
         * Header from which the API version is read when
         * {@link com.arc_e_tect.mfa.framework.infrastructure.inbound.web.strategy.HeaderVersionExtractionStrategy}
         * is configured.
         */
        private String versionHeader = "X-API-Version";

        /**
         * Names of the frontend channels, such as {@code web} and {@code mobile}, that can
         * follow the version in the path when
         * {@link com.arc_e_tect.mfa.framework.infrastructure.inbound.web.strategy.PathVersionExtractionStrategy}
         * is configured.
         * A segment that isn't listed here is a part of the resource's path.
         */
        private java.util.List<String> channels = java.util.List.of();

        public String getVersionHeader() { return versionHeader; }
        public void setVersionHeader(String versionHeader) { this.versionHeader = versionHeader; }
        public java.util.List<String> getChannels() { return channels; }
        public void setChannels(java.util.List<String> channels) { this.channels = channels; }
    }

    /**
     * The operations of the MFE-facing API that the MFA forwards, {@code mfe-adapter.exposed-operations.*}.
     * Every other request gets {@code 404}, without a call to the microservice, unless
     * {@code pass-through} is on; see
     * {@link com.arc_e_tect.mfa.framework.infrastructure.inbound.web.ExposedOperations}.
     */
    public static class ExposedOperations {
        /** Forwards every request, listed or not: a development aid, never for production. */
        private boolean passThrough = false;

        /** The operations, in order: the first that matches a request applies. */
        private List<Operation> operations = new ArrayList<>();

        public boolean isPassThrough() { return passThrough; }
        public void setPassThrough(boolean passThrough) { this.passThrough = passThrough; }
        public List<Operation> getOperations() { return operations; }
        public void setOperations(List<Operation> operations) { this.operations = operations; }

        /** One operation of the MFE-facing API. */
        public static class Operation {
            /** The HTTP methods; at least one. */
            private Set<HttpMethod> methods = Set.of();

            /**
             * The path the MFE calls, as a Spring path pattern: {@code {name}} matches one segment,
             * as in an OpenAPI path, and a trailing {@code **} any number.
             */
            private String path;

            /**
             * The API-key scopes of which the request needs one; empty for any.
             * Needs gateway trust, which verifies the scope.
             */
            private Set<ApiKeyScope> scopes = Set.of();

            public Set<HttpMethod> getMethods() { return methods; }
            public void setMethods(Set<HttpMethod> methods) { this.methods = methods; }
            public String getPath() { return path; }
            public void setPath(String path) { this.path = path; }
            public Set<ApiKeyScope> getScopes() { return scopes; }
            public void setScopes(Set<ApiKeyScope> scopes) { this.scopes = scopes; }
        }
    }

    public static class Routing {
        /**
         * Static path mappings: keys are incoming path prefixes, values are
         * the replacement prefixes to use when forwarding.
         * Used by {@link com.arc_e_tect.mfa.framework.domain.spi.PathMappingRoutingStrategy}.
         */
        private java.util.Map<String, String> pathMappings = new java.util.LinkedHashMap<>();

        public java.util.Map<String, String> getPathMappings() { return pathMappings; }
        public void setPathMappings(java.util.Map<String, String> pathMappings) { this.pathMappings = pathMappings; }
    }

}
