package com.arc_e_tect.book.sedr.familyties.application.port.inbound.result;

import java.util.UUID;

/**
 * A person as the inbound ports return it.
 */
public record PersonResult(UUID id, String firstName, String lastName) {
}
