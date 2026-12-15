package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.security;

import org.springframework.boot.context.properties.source.InvalidConfigurationPropertyValueException;

/**
 * The startup check that a security capability's prerequisite is on.
 */
final class Prerequisites {

    private Prerequisites() {
    }

    /**
     * Stops the application when a capability is on and its prerequisite is off.
     *
     * @param prerequisiteEnabled whether the prerequisite is on
     * @param capability          the property that switches the capability on
     * @param prerequisite        the property that switches the prerequisite on
     */
    static void require(boolean prerequisiteEnabled, String capability, String prerequisite) {
        if (!prerequisiteEnabled) {
            throw new InvalidConfigurationPropertyValueException(capability, true,
                    "it requires " + prerequisite + "=true");
        }
    }
}
