package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security;

import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.MfeAdapterProperties;
import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.SessionController;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.session.autoconfigure.DefaultCookieSerializerCustomizer;
import org.springframework.boot.web.server.Cookie;
import org.springframework.boot.web.server.Cookie.SameSite;
import org.springframework.boot.web.server.autoconfigure.ServerProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;

import java.util.Objects;

/**
 * The session capability, {@code mfe-adapter.security.session.enabled=true}:
 * a valid session for every proxied request, and {@code GET /auth/session}, with
 * which the MFE checks whether there is one.
 *
 * <p>Spring Session keeps the sessions, by default in the application's database
 * (Spring Boot's JDBC auto-configuration).
 * A {@link org.springframework.session.SessionRepository} bean of the application,
 * or another Spring Session module, replaces that store.
 *
 * <p>The cookie follows Spring Boot's {@code server.servlet.session.cookie.*}, with
 * secure defaults for what is not configured.
 *
 * <p>A session cookie needs protection against cross-site request forgery, so the
 * capability includes that: the security chain requires the token of the
 * {@link CsrfTokenRepository} bean, which the application can replace.
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "mfe-adapter.security.session", name = "enabled", havingValue = "true")
@EnableConfigurationProperties({MfeAdapterProperties.class, ServerProperties.class})
public class SessionAutoConfiguration {

    private static final String DEFAULT_COOKIE_NAME = "MFESESSION";
    private static final String CSRF_COOKIE_NAME = "XSRF-TOKEN";
    private static final String ROOT = "/";

    @Bean
    @ConditionalOnMissingBean
    public SessionController sessionController() {
        return new SessionController();
    }

    /**
     * The framework's defaults for the session cookie: {@code MFESESSION}, Secure,
     * SameSite=Lax and path {@code /}.
     * The cookie is always HttpOnly, and gets the {@code __Host-} prefix when it
     * meets the browsers' conditions for it: Secure, path {@code /} and no domain.
     *
     * <p>Spring Boot reads {@code server.servlet.session.cookie.*} only with an embedded
     * server; in a war deployment it would leave SameSite out.
     * That is why every attribute that matters for security is set here.
     * A customizer of the application runs later, so it has the last word.
     */
    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public DefaultCookieSerializerCustomizer mfeAdapterSessionCookie(ServerProperties serverProperties) {
        Cookie cookie = serverProperties.getServlet().getSession().getCookie();
        String name = Objects.requireNonNullElse(cookie.getName(), DEFAULT_COOKIE_NAME);
        CookieAttributes attributes = CookieAttributes.of(cookie);

        return serializer -> {
            serializer.setCookieName(attributes.nameInBrowser(name));
            serializer.setUseSecureCookie(attributes.secure());
            serializer.setCookiePath(attributes.path());
            serializer.setUseHttpOnlyCookie(true);
            serializer.setSameSite(attributes.sameSite());
            if (attributes.domain() != null) {
                serializer.setDomainName(attributes.domain());
            }
        };
    }

    /**
     * The CSRF token, in the cookie {@code XSRF-TOKEN} that the MFE repeats in the header
     * {@code X-XSRF-TOKEN}.
     * The cookie has the attributes of the session cookie, and the {@code __Host-} prefix
     * under the same conditions, which keeps a sibling subdomain from planting a token.
     * Only HttpOnly is missing: the MFE's JavaScript has to read it.
     */
    @Bean
    @ConditionalOnMissingBean
    public CsrfTokenRepository csrfTokenRepository(ServerProperties serverProperties) {
        CookieAttributes attributes = CookieAttributes.of(serverProperties.getServlet().getSession().getCookie());

        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        repository.setCookieName(attributes.nameInBrowser(CSRF_COOKIE_NAME));
        repository.setCookiePath(attributes.path());
        repository.setCookieCustomizer(cookie -> cookie
                .secure(attributes.secure())
                .domain(attributes.domain())
                .sameSite(attributes.sameSite()));
        return repository;
    }

    // What the session cookie and the CSRF token's cookie have in common
    private record CookieAttributes(boolean secure, String path, String domain, String sameSite) {

        static CookieAttributes of(Cookie cookie) {
            return new CookieAttributes(
                    Objects.requireNonNullElse(cookie.getSecure(), true),
                    Objects.requireNonNullElse(cookie.getPath(), ROOT),
                    cookie.getDomain(),
                    Objects.requireNonNullElse(cookie.getSameSite(), SameSite.LAX).attributeValue());
        }

        String nameInBrowser(String name) {
            boolean hostOnly = secure && ROOT.equals(path) && domain == null;
            return hostOnly ? "__Host-" + name : name;
        }
    }
}
