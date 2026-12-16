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
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "mfe-adapter.security.session", name = "enabled", havingValue = "true")
@EnableConfigurationProperties({MfeAdapterProperties.class, ServerProperties.class})
public class SessionAutoConfiguration {

    private static final String DEFAULT_COOKIE_NAME = "MFESESSION";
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
        boolean secure = Objects.requireNonNullElse(cookie.getSecure(), true);
        String path = Objects.requireNonNullElse(cookie.getPath(), ROOT);
        String domain = cookie.getDomain();
        boolean hostOnly = secure && ROOT.equals(path) && domain == null;
        SameSite sameSite = Objects.requireNonNullElse(cookie.getSameSite(), SameSite.LAX);

        return serializer -> {
            serializer.setCookieName(hostOnly ? "__Host-" + name : name);
            serializer.setUseSecureCookie(secure);
            serializer.setCookiePath(path);
            serializer.setUseHttpOnlyCookie(true);
            serializer.setSameSite(sameSite.attributeValue());
            if (domain != null) {
                serializer.setDomainName(domain);
            }
        };
    }
}
