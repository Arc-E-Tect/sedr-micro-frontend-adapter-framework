package com.arc_e_tect.book.sedr.familyties.application.port.inbound.command;

/**
 * Asks to add the person with the given name to the family.
 */
public record AddPersonCommand(String firstName, String lastName) {
}
