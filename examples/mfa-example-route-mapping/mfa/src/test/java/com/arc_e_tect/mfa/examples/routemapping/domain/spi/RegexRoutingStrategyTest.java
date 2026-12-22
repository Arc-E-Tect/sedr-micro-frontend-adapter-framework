package com.arc_e_tect.mfa.examples.routemapping.domain.spi;

import com.arc_e_tect.mfa.framework.domain.model.ProxiedRequest;
import com.arc_e_tect.mfa.examples.routemapping.infrastructure.config.RouteMappingProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("RegexRoutingStrategy")
class RegexRoutingStrategyTest {

    private ProxiedRequest requestWith(String path) {
        return ProxiedRequest.builder().method("GET").path(path).build();
    }

    private RegexRoutingStrategy regexStrategy(String pattern, String replacement) {
        RouteMappingProperties props = new RouteMappingProperties();
        props.getRouting().setPathPattern(pattern);
        props.getRouting().setPathReplacement(replacement);
        return new RegexRoutingStrategy(props);
    }

    @Test
    @DisplayName("Regex – strips dutch segment between version and resource")
    void regex_stripsDutchSegment() {
        RegexRoutingStrategy strategy = regexStrategy("^(/v\\d+)/dutch(/.+)$", "$1$2");

        assertThat(strategy.resolvePath(requestWith("/v1/dutch/familyties"))).isEqualTo("/v1/familyties");
    }

    @Test
    @DisplayName("Regex – preserves query-less path with sub-resource")
    void regex_preservesSubResource() {
        RegexRoutingStrategy strategy = regexStrategy("^(/v\\d+)/dutch(/.+)$", "$1$2");

        assertThat(strategy.resolvePath(requestWith("/v1/dutch/familyties/lastnames/Smith")))
                .isEqualTo("/v1/familyties/lastnames/Smith");
    }

    @Test
    @DisplayName("Regex – non-matching path returned unchanged (e.g. /actuator/health)")
    void regex_noMatch_returnsOriginal() {
        RegexRoutingStrategy strategy = regexStrategy("^(/v\\d+)/dutch(/.+)$", "$1$2");

        assertThat(strategy.resolvePath(requestWith("/actuator/health"))).isEqualTo("/actuator/health");
    }

    @Test
    @DisplayName("Regex – pattern matches highest available version segment")
    void regex_highVersionNumber() {
        RegexRoutingStrategy strategy = regexStrategy("^(/v\\d+)/dutch(/.+)$", "$1$2");

        assertThat(strategy.resolvePath(requestWith("/v12/dutch/familyties"))).isEqualTo("/v12/familyties");
    }
}
