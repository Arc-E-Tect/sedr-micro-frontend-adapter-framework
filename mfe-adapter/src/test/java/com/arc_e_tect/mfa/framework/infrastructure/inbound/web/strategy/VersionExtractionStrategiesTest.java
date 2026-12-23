package com.arc_e_tect.mfa.framework.infrastructure.inbound.web.strategy;

import com.arc_e_tect.mfa.framework.infrastructure.config.MfeAdapterProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Version extraction strategies")
class VersionExtractionStrategiesTest {

    // -----------------------------------------------------------------
    // HeaderVersionExtractionStrategy
    // -----------------------------------------------------------------

    @Test
    @DisplayName("Header strategy – header present → returns versioned path with original URI")
    void header_headerPresent_returnsVersionedPath() {
        MfeAdapterProperties props = new MfeAdapterProperties();
        props.getVersioning().setVersionHeader("X-API-Version");
        HeaderVersionExtractionStrategy strategy = new HeaderVersionExtractionStrategy(props);

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/v1/persons");
        req.addHeader("X-API-Version", "1");

        VersionedPath vp = strategy.extract(req);

        assertThat(vp).isNotNull();
        assertThat(vp.version()).isEqualTo("1");
        assertThat(vp.strippedPath()).isEqualTo("/v1/persons");
    }

    @Test
    @DisplayName("Header strategy – header absent → returns null")
    void header_headerAbsent_returnsNull() {
        MfeAdapterProperties props = new MfeAdapterProperties();
        HeaderVersionExtractionStrategy strategy = new HeaderVersionExtractionStrategy(props);
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/v1/persons");

        VersionedPath vp = strategy.extract(req);

        assertThat(vp).isNull();
    }

    @Test
    @DisplayName("Header strategy – header blank → returns null")
    void header_headerBlank_returnsNull() {
        MfeAdapterProperties props = new MfeAdapterProperties();
        HeaderVersionExtractionStrategy strategy = new HeaderVersionExtractionStrategy(props);
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/v1/persons");
        req.addHeader("X-API-Version", "   ");

        VersionedPath vp = strategy.extract(req);

        assertThat(vp).isNull();
    }

    @Test
    @DisplayName("Header strategy – under a servlet context path → returns the path within the application")
    void header_contextPath_returnsPathWithinApplication() {
        HeaderVersionExtractionStrategy strategy = new HeaderVersionExtractionStrategy(new MfeAdapterProperties());
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/mfa/v1/items");
        req.setContextPath("/mfa");
        req.addHeader("X-API-Version", "1");

        assertThat(strategy.extract(req)).isEqualTo(new VersionedPath("1", "/v1/items", null));
    }

    // -----------------------------------------------------------------
    // PathVersionExtractionStrategy
    // -----------------------------------------------------------------

    @ParameterizedTest(name = "{0} → version {1}, path {2}")
    @CsvSource({
            "/v1/persons,                 1,  /persons",
            "/v1/persons/42,              1,  /persons/42",
            "/v1/persons/42/addresses/7,  1,  /persons/42/addresses/7",
            "/v1/persons/,                1,  /persons/",
            "/v1/web/persons,             1,  /web/persons",
            "/v12/persons,                12, /persons",
            "/v1/42,                      1,  /42",
            "/v1/,                        1,  /",
            "/v1,                         1,  /"})
    @DisplayName("Path strategy – without configured channels only the version is stripped")
    void path_noChannels_onlyVersionIsStripped(String path, String version, String strippedPath) {
        assertThat(extractFromPath(path)).isEqualTo(new VersionedPath(version, strippedPath, null));
    }

    @ParameterizedTest(name = "{0} → version {1}, channel {2}, path {3}")
    @CsvSource({
            "/v2/web/persons,             2, web,     /persons",
            "/v2/web/persons/42,          2, web,     /persons/42",
            "/v1/mobile/persons,          1, mobile,  /persons",
            "/v2/web,                     2, web,     /",
            "/v2/web/,                    2, web,     /",
            "/v2/web/web,                 2, web,     /web"})
    @DisplayName("Path strategy – a configured channel after the version is extracted and stripped")
    void path_configuredChannel_isStripped(String path, String version, String channel, String strippedPath) {
        assertThat(extractFromPath(path, "web", "mobile"))
                .isEqualTo(new VersionedPath(version, strippedPath, channel));
    }

    @ParameterizedTest(name = "{0} → path {1}")
    @CsvSource({
            "/v2/persons,          /persons",
            "/v2/persons/web,      /persons/web",
            "/v2/agentic/persons,  /agentic/persons",
            "/v2/website/persons,  /website/persons",
            "/v2/WEB/persons,      /WEB/persons"})
    @DisplayName("Path strategy – a segment that isn't a configured channel is never stripped")
    void path_notAChannel_isNotStripped(String path, String strippedPath) {
        assertThat(extractFromPath(path, "web", "mobile")).isEqualTo(new VersionedPath("2", strippedPath, null));
    }

    @Test
    @DisplayName("Path strategy – a channel name is a name, not a pattern")
    void path_channelName_isTakenLiterally() {
        assertThat(extractFromPath("/v2/web/persons", "w.b")).isEqualTo(new VersionedPath("2", "/web/persons", null));
        assertThat(extractFromPath("/v2/w.b/persons", "w.b")).isEqualTo(new VersionedPath("2", "/persons", "w.b"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/persons", "/web/persons", "/persons/v1", "/v/persons", "/version1/persons", "/v1beta/persons"})
    @DisplayName("Path strategy – a path without a version → returns null")
    void path_nonVersionedPath_returnsNull(String path) {
        assertThat(extractFromPath(path, "web")).isNull();
    }

    @ParameterizedTest(name = "{0} → version {1}, channel {2}, path {3}")
    @CsvSource({
            "/mfa/v1/items,      1, ,     /items",
            "/mfa/v2/web/items,  2, web,  /items"})
    @DisplayName("Path strategy – under a servlet context path → reads the version from the path within the application")
    void path_contextPath_readsPathWithinApplication(String path, String version, String channel, String strippedPath) {
        MfeAdapterProperties props = new MfeAdapterProperties();
        props.getVersioning().setChannels(List.of("web"));
        MockHttpServletRequest req = new MockHttpServletRequest("GET", path);
        req.setContextPath("/mfa");

        assertThat(new PathVersionExtractionStrategy(props).extract(req))
                .isEqualTo(new VersionedPath(version, strippedPath, channel));
    }

    private static VersionedPath extractFromPath(String path, String... channels) {
        MfeAdapterProperties props = new MfeAdapterProperties();
        props.getVersioning().setChannels(List.of(channels));
        return new PathVersionExtractionStrategy(props).extract(new MockHttpServletRequest("GET", path));
    }

    // -----------------------------------------------------------------
    // VersionedPath record
    // -----------------------------------------------------------------

    @Test
    @DisplayName("VersionedPath – constructor and accessors work correctly")
    void versionedPath_accessors() {
        VersionedPath vp = new VersionedPath("3", "/api/v3/items");

        assertThat(vp.version()).isEqualTo("3");
        assertThat(vp.strippedPath()).isEqualTo("/api/v3/items");
        assertThat(vp.channel()).as("no channel given").isNull();
        assertThat(new VersionedPath("3", "/items", "web").channel()).isEqualTo("web");
    }
}
