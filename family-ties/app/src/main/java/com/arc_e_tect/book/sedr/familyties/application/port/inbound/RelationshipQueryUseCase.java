package com.arc_e_tect.book.sedr.familyties.application.port.inbound;

import java.util.List;

import com.arc_e_tect.book.sedr.familyties.application.port.inbound.query.FindRelationsQuery;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.result.PersonResult;

public interface RelationshipQueryUseCase {
    List<PersonResult> findRelations(FindRelationsQuery query);
}
