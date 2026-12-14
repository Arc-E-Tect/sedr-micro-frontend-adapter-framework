package com.arc_e_tect.book.sedr.familyties.application.port.inbound.query;

/**
 * Asks for the persons related by {@code type} to anyone with the given last name; {@code type} names a relationship type, in any case.
 */
public record FindRelationsQuery(String lastName, String type) {
}
