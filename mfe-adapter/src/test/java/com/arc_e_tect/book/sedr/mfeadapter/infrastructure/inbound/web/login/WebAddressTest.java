package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.login;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The pages a browser can be sent to after a login, and the addresses that aren't one.
 */
@DisplayName("WebAddress")
class WebAddressTest {

    @ParameterizedTest(name = "{0} → origin {1}, path {2}")
    @CsvSource({
            "https://mfe.example.com/persons,      https://mfe.example.com:443,  /persons",
            "http://mfe.example.com/persons,       http://mfe.example.com:80,    /persons",
            "https://mfe.example.com:8443/persons, https://mfe.example.com:8443, /persons",
            "http://mfe.example.com:8080/persons,  http://mfe.example.com:8080,  /persons",
            "HTTPS://MFE.Example.com/Persons,      https://mfe.example.com:443,  /Persons",
            "https://mfe.example.com,              https://mfe.example.com:443,  /",
    })
    @DisplayName("an http(s) address: scheme and host in lower case, the port always present, the path as written")
    void absolute(String address, String origin, String path) {
        assertThat(WebAddress.parse(address)).contains(new WebAddress(origin, path));
        assertThat(WebAddress.parse(address)).get().extracting(WebAddress::isAbsolute).isEqualTo(true);
    }

    @Test
    @DisplayName("a path: on the current site, so without an origin")
    void path() {
        assertThat(WebAddress.parse("/persons/1")).contains(new WebAddress("", "/persons/1"));
        assertThat(WebAddress.parse("/persons/1")).get().extracting(WebAddress::isAbsolute).isEqualTo(false);
    }

    @Test
    @DisplayName("its path, for matching with a path pattern")
    void pathContainer() {
        assertThat(WebAddress.parse("https://mfe.example.com/persons/1").orElseThrow().pathContainer().value())
                .isEqualTo("/persons/1");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
            "ftp://mfe.example.com/persons",
            "javascript:alert(1)",
            "mailto:someone@example.com",
            "persons",
            "https:/persons",
            "https://user@mfe.example.com/persons",
            "//evil.example.com/persons",
            "/\\evil.example.com",
            "/persons/../admin",
            "/persons/./1",
            "https://mfe.example.com/persons/..",
            "/persons/%2e%2e/admin",
            "/persons%2fadmin",
            "/persons%5cadmin",
            "/persons/%252e%252e/admin",
    })
    @DisplayName("not a page a browser can be sent to without doubt")
    void notAPage(String address) {
        assertThat(WebAddress.parse(address)).isEmpty();
    }
}
