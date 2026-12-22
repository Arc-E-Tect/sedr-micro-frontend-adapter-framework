package com.arc_e_tect.mfa.examples.payloadshaping.infrastructure.config;

import com.arc_e_tect.mfa.examples.payloadshaping.domain.spi.DutchToEnglishRequestTransformer;
import com.arc_e_tect.mfa.examples.payloadshaping.domain.spi.EnglishToDutchResponseTransformer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import tools.jackson.databind.ObjectMapper;

/**
 * Spring configuration that registers the payload-shaping transformer beans.
 *
 * <p>Active only when the {@code payload-shaper} Spring profile is set.
 * Both beans are picked up by the MFA framework's proxy pipeline via the
 * {@link com.arc_e_tect.mfa.examples.payloadshaping.domain.spi.RequestTransformer} and
 * {@link com.arc_e_tect.mfa.examples.payloadshaping.domain.spi.ResponseTransformer} SPI contracts.
 */
@Configuration
@Profile("payload-shaper")
public class PayloadShapingConfiguration {

    @Bean
    public DutchToEnglishRequestTransformer dutchToEnglishRequestTransformer(ObjectMapper objectMapper) {
        return new DutchToEnglishRequestTransformer(objectMapper);
    }

    @Bean
    public EnglishToDutchResponseTransformer englishToDutchResponseTransformer(ObjectMapper objectMapper) {
        return new EnglishToDutchResponseTransformer(objectMapper);
    }
}
