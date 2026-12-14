package com.arc_e_tect.book.sedr.familyties.application.port.inbound.query;

/**
 * Asks for one page of the persons with the given last name.
 */
public record FindFamilyMembersQuery(String lastName, int page, int size) {
}
