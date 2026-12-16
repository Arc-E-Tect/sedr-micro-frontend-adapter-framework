package com.arc_e_tect.book.sedr.mfeadapter.infrastructure.inbound.web.login;

import com.arc_e_tect.book.sedr.mfeadapter.infrastructure.config.MfeAdapterProperties;
import org.springframework.boot.context.properties.source.InvalidConfigurationPropertyValueException;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;
import org.springframework.web.util.pattern.PatternParseException;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The pages the login may send a user to, so it can't be used to send one to a
 * page elsewhere (an open redirect).
 *
 * <p>An entry of the allow-list is a path pattern ({@code /persons/**}), or an
 * address with a path pattern ({@code https://mfe.example.com/persons/**}).
 * Scheme, host and port have to be the same; only the path can have wildcards.
 * The default page is always allowed.
 */
public class PagesAfterLogin {

    private static final Pattern ENTRY = Pattern.compile("(https?://[^/]+)?(/(?!/).*)");

    private final String defaultPage;
    private final List<Entry> allowed;

    /**
     * @param login the settings {@code mfe-adapter.login.*}
     * @throws InvalidConfigurationPropertyValueException when an address in them isn't usable
     */
    public PagesAfterLogin(MfeAdapterProperties.Login login) {
        this.defaultPage = login.getDefaultRedirectUri();
        if (WebAddress.parse(defaultPage).isEmpty()) {
            throw new InvalidConfigurationPropertyValueException("mfe-adapter.login.default-redirect-uri", defaultPage,
                    "it must be a path or an http(s) address");
        }
        this.allowed = login.getAllowedRedirectUris().stream().map(Entry::parse).toList();
    }

    /** The page for a login that asks for none. */
    String defaultPage() {
        return defaultPage;
    }

    boolean allows(String page) {
        return page.equals(defaultPage) || WebAddress.parse(page)
                .filter(address -> allowed.stream().anyMatch(entry -> entry.matches(address)))
                .isPresent();
    }

    private record Entry(String origin, PathPattern path) {

        static Entry parse(String entry) {
            Matcher parts = ENTRY.matcher(entry);
            if (parts.matches()) {
                try {
                    PathPattern path = PathPatternParser.defaultInstance.parse(parts.group(2));
                    // Without an address the page is on the current site
                    return WebAddress.parse(parts.group(1) == null ? "/" : parts.group(1))
                            .map(site -> new Entry(site.origin(), path))
                            .orElseThrow(() -> unusable(entry));
                } catch (PatternParseException e) {
                    throw unusable(entry);
                }
            }
            throw unusable(entry);
        }

        boolean matches(WebAddress address) {
            return origin.equals(address.origin()) && path.matches(address.pathContainer());
        }

        private static InvalidConfigurationPropertyValueException unusable(String entry) {
            return new InvalidConfigurationPropertyValueException("mfe-adapter.login.allowed-redirect-uris", entry,
                    "an entry must be a path pattern, such as /persons/**, or an http(s) address with one, "
                            + "such as https://mfe.example.com/persons/**");
        }
    }
}
