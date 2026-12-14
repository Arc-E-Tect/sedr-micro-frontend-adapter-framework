package com.arc_e_tect.book.sedr.familyties.application.port.inbound.result;

import java.util.UUID;

/**
 * A relationship as the inbound ports return it; {@code type} is the name of the relationship type.
 */
public record RelationshipResult(UUID id, UUID fromPersonId, UUID toPersonId, String type) {
}
