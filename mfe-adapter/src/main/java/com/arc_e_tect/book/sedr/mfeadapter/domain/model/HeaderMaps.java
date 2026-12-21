package com.arc_e_tect.book.sedr.mfeadapter.domain.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Header names are case-insensitive (RFC 9110, section 5.1): a copy of a message's headers in
 * which a header is found whatever the spelling of its name.
 */
final class HeaderMaps {

    private HeaderMaps() {
    }

    /**
     * @param headers the headers by name; a header without a name is left out, and the values of
     *                names that differ only in case are joined
     * @return a case-insensitive, unmodifiable copy
     */
    static Map<String, List<String>> caseInsensitiveCopy(Map<String, List<String>> headers) {
        Map<String, List<String>> copy = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        if (headers != null) {
            headers.forEach((name, values) -> {
                if (name != null) {
                    List<String> joined = copy.computeIfAbsent(name, n -> new ArrayList<>());
                    if (values != null) {
                        joined.addAll(values);
                    }
                }
            });
        }
        copy.replaceAll((name, values) -> Collections.unmodifiableList(values));
        return Collections.unmodifiableMap(copy);
    }
}
