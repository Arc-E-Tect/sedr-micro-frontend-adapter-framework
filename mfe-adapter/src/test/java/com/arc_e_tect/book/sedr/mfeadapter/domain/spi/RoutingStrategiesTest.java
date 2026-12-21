package com.arc_e_tect.book.sedr.mfeadapter.domain.spi;

import com.arc_e_tect.book.sedr.mfeadapter.domain.model.ProxiedRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Routing strategies")
class RoutingStrategiesTest {

    private ProxiedRequest requestWith(String path) {
        return ProxiedRequest.builder().method("GET").path(path).build();
    }

    // -----------------------------------------------------------------
    // PassThroughRoutingStrategy
    // -----------------------------------------------------------------

    @Test
    @DisplayName("PassThrough – returns original path unchanged")
    void passThrough_returnsOriginalPath() {
        PassThroughRoutingStrategy strategy = new PassThroughRoutingStrategy();
        assertThat(strategy.resolvePath(requestWith("/v1/persons"))).isEqualTo("/v1/persons");
    }

    // -----------------------------------------------------------------
    // PrefixStrippingRoutingStrategy
    // -----------------------------------------------------------------

    @Test
    @DisplayName("PrefixStripping – strips configured context-path prefix")
    void prefixStripping_stripsPrefix() {
        PrefixStrippingRoutingStrategy strategy = new PrefixStrippingRoutingStrategy("/api");

        assertThat(strategy.resolvePath(requestWith("/api/persons"))).isEqualTo("/persons");
    }

    @Test
    @DisplayName("PrefixStripping – stripped path empty → returns /")
    void prefixStripping_emptyRemainder_returnsRoot() {
        PrefixStrippingRoutingStrategy strategy = new PrefixStrippingRoutingStrategy("/api");

        assertThat(strategy.resolvePath(requestWith("/api"))).isEqualTo("/");
    }

    @Test
    @DisplayName("PrefixStripping – path does not start with prefix → returned unchanged")
    void prefixStripping_noMatch_returnsOriginal() {
        PrefixStrippingRoutingStrategy strategy = new PrefixStrippingRoutingStrategy("/api");

        assertThat(strategy.resolvePath(requestWith("/other/path"))).isEqualTo("/other/path");
    }

    @Test
    @DisplayName("PrefixStripping – no context-path → path unchanged")
    void prefixStripping_nullContextPath_returnsOriginal() {
        PrefixStrippingRoutingStrategy strategy = new PrefixStrippingRoutingStrategy(null);

        assertThat(strategy.resolvePath(requestWith("/v1/persons"))).isEqualTo("/v1/persons");
    }

    @Test
    @DisplayName("PrefixStripping – blank context-path → path unchanged")
    void prefixStripping_blankContextPath_returnsOriginal() {
        PrefixStrippingRoutingStrategy strategy = new PrefixStrippingRoutingStrategy("  ");

        assertThat(strategy.resolvePath(requestWith("/v1/persons"))).isEqualTo("/v1/persons");
    }

    // -----------------------------------------------------------------
    // PathMappingRoutingStrategy
    // -----------------------------------------------------------------

    @Test
    @DisplayName("PathMapping – matches longest prefix and replaces it")
    void pathMapping_longestPrefixWins() {
        PathMappingRoutingStrategy strategy = new PathMappingRoutingStrategy(Map.of(
                "/api/v1", "/v1",
                "/api/v1/persons", "/persons"
        ));

        // /api/v1/persons should match the longer prefix
        assertThat(strategy.resolvePath(requestWith("/api/v1/persons/123")))
                .isEqualTo("/persons/123");
    }

    @Test
    @DisplayName("PathMapping – later changes to the given mappings don't change the strategy")
    void pathMapping_copiesTheMappings() {
        Map<String, String> mappings = new LinkedHashMap<>(Map.of("/api/v1", "/v1"));
        PathMappingRoutingStrategy strategy = new PathMappingRoutingStrategy(mappings);
        mappings.put("/api/v1", "/changed");

        assertThat(strategy.resolvePath(requestWith("/api/v1/persons"))).isEqualTo("/v1/persons");
    }

    @Test
    @DisplayName("PathMapping – no prefix match → path returned unchanged")
    void pathMapping_noMatch_returnsOriginal() {
        PathMappingRoutingStrategy strategy = new PathMappingRoutingStrategy(Map.of("/api/v1", "/v1"));

        assertThat(strategy.resolvePath(requestWith("/other/path"))).isEqualTo("/other/path");
    }

    @Test
    @DisplayName("PathMapping – empty mappings → path returned unchanged")
    void pathMapping_emptyMappings_returnsOriginal() {
        PathMappingRoutingStrategy strategy = new PathMappingRoutingStrategy(Map.of());

        assertThat(strategy.resolvePath(requestWith("/v1/persons"))).isEqualTo("/v1/persons");
    }

    @Test
    @DisplayName("PathMapping – null mappings → path returned unchanged")
    void pathMapping_nullMappings_returnsOriginal() {
        PathMappingRoutingStrategy strategy = new PathMappingRoutingStrategy(null);

        assertThat(strategy.resolvePath(requestWith("/v1/persons"))).isEqualTo("/v1/persons");
    }
}
