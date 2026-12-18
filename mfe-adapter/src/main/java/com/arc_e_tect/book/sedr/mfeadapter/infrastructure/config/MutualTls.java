package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config;

import org.springframework.boot.context.properties.source.InvalidConfigurationPropertyValueException;
import org.springframework.boot.ssl.SslBundle;

import java.util.Locale;

/**
 * The startup check of {@code mfe-adapter.security.mtls.enabled=true}: a connection to a
 * service uses mutual TLS only when its address is {@code https} and its SSL bundle has a
 * client certificate.
 */
public final class MutualTls {

    private static final String SWITCH = "mfe-adapter.security.mtls.enabled=true";

    private MutualTls() {
    }

    /**
     * Stops the application when the connection to this service wouldn't use mutual TLS.
     *
     * @param service         the service's name under {@code spring.http.serviceclient}
     * @param addressProperty the property that holds the service's address
     * @param address         the service's address
     * @param clients         the clients, with the service's SSL bundle
     */
    public static void require(String service, String addressProperty, String address, OutboundHttpClients clients) {
        if (address == null || !address.toLowerCase(Locale.ROOT).startsWith("https://")) {
            throw new InvalidConfigurationPropertyValueException(addressProperty, address,
                    SWITCH + " needs an https address");
        }
        SslBundle bundle = clients.sslBundle(service);
        if (bundle == null || bundle.getStores().getKeyStore() == null) {
            throw new InvalidConfigurationPropertyValueException(
                    "spring.http.serviceclient." + service + ".ssl.bundle", null,
                    SWITCH + " needs an SSL bundle with a client certificate for the " + service
                            + ", here or under spring.http.clients.ssl.bundle");
        }
    }
}
