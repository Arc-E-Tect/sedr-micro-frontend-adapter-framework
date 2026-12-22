package com.arc_e_tect.mfa.examples.security.gateway;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.util.Map;

/**
 * The gateway's configuration.
 *
 * @param mfaUri  where the MFA listens
 * @param apiKeys the known API keys, each with its scope
 */
@ConfigurationProperties("gateway")
public record GatewayProperties(URI mfaUri, Map<String, ApiKeyScope> apiKeys) {
}
