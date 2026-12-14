package com.arc_e_tect.book.sedr.familyties.application.port.inbound;

import com.arc_e_tect.book.sedr.familyties.application.port.inbound.command.AddRelationshipCommand;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.result.RelationshipResult;

public interface RelationshipCommandUseCase {
    RelationshipResult addRelationship(AddRelationshipCommand command);
}
