package com.arc_e_tect.book.sedr.familyties.application.port.inbound.command;

/**
 * Asks to record that one person relates to another; {@code type} names a relationship type, in any case.
 */
public record AddRelationshipCommand(String fromFirstName, String fromLastName, String toFirstName, String toLastName, String type) {
}
