package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.login;

import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.MfeAdapterProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.source.InvalidConfigurationPropertyValueException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The allow-list of the pages a login may end on, which keeps the login from being an open redirect.
 */
@DisplayName("PagesAfterLogin")
class PagesAfterLoginTest {

    @Test
    @DisplayName("the default page: the page for a login that asks for none, and always allowed")
    void defaultPage() {
        PagesAfterLogin pages = pages("/home");

        assertThat(pages.defaultPage()).isEqualTo("/home");
        assertThat(pages.allows("/home")).isTrue();
        assertThat(pages.allows("/persons")).isFalse();
    }

    @Test
    @DisplayName("an absolute default page: allowed as written")
    void absoluteDefaultPage() {
        assertThat(pages("https://mfe.example.com/home").allows("https://mfe.example.com/home")).isTrue();
    }

    @Test
    @DisplayName("a path pattern: allows the paths on the current site that match it")
    void pathPattern() {
        PagesAfterLogin pages = pages("/", "/persons/**", "/about");

        assertThat(pages.allows("/persons")).isTrue();
        assertThat(pages.allows("/persons/1")).isTrue();
        assertThat(pages.allows("/about")).isTrue();
        assertThat(pages.allows("/admin")).isFalse();
        assertThat(pages.allows("https://mfe.example.com/persons/1")).isFalse();
    }

    @Test
    @DisplayName("an address with a path pattern: allows the addresses with the same scheme, host and port")
    void addressWithPathPattern() {
        PagesAfterLogin pages = pages("/", "https://mfe.example.com/persons/**");

        assertThat(pages.allows("https://mfe.example.com/persons/1")).isTrue();
        assertThat(pages.allows("https://MFE.example.com:443/persons/1")).isTrue();
        assertThat(pages.allows("https://mfe.example.com/admin")).isFalse();
        assertThat(pages.allows("http://mfe.example.com/persons/1")).isFalse();
        assertThat(pages.allows("https://mfe.example.com:8443/persons/1")).isFalse();
        assertThat(pages.allows("https://evil.example.com/persons/1")).isFalse();
        assertThat(pages.allows("/persons/1")).isFalse();
    }

    @Test
    @DisplayName("a page that isn't one without doubt: never allowed, whatever the allow-list says")
    void ambiguousPage() {
        PagesAfterLogin pages = pages("/", "/**");

        assertThat(pages.allows("/persons")).isTrue();
        assertThat(pages.allows("//evil.example.com/persons")).isFalse();
        assertThat(pages.allows("/persons/../admin")).isFalse();
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"persons/**", "//evil.example.com/**", "ftp://mfe.example.com/**",
            "https://mfe.example.com", "https://user@mfe.example.com/**", "/persons/{id", "/**/persons/**"})
    @DisplayName("an entry that is no path pattern, nor an http(s) address with one: refused at startup")
    void unusableEntry(String entry) {
        assertThatThrownBy(() -> pages("/", entry))
                .isInstanceOf(InvalidConfigurationPropertyValueException.class)
                .hasMessageContaining("mfe-adapter.login.allowed-redirect-uris");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"home", "//evil.example.com", "ftp://mfe.example.com/home"})
    @DisplayName("a default page that is no path, nor an http(s) address: refused at startup")
    void unusableDefaultPage(String page) {
        assertThatThrownBy(() -> pages(page))
                .isInstanceOf(InvalidConfigurationPropertyValueException.class)
                .hasMessageContaining("mfe-adapter.login.default-redirect-uri");
    }

    private static PagesAfterLogin pages(String defaultPage, String... allowed) {
        MfeAdapterProperties.Login login = new MfeAdapterProperties.Login();
        login.setDefaultRedirectUri(defaultPage);
        login.setAllowedRedirectUris(List.of(allowed));
        return new PagesAfterLogin(login);
    }
}
