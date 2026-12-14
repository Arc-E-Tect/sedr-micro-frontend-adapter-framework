package com.arc_e_tect.examples.familyties.application.port.inbound.command;

/**
 * Asks to remove the person with the given name from the family.
 */
public record DeletePersonCommand(String firstName, String lastName) {
}
