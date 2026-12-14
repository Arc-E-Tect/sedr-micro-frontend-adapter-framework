package com.arc_e_tect.book.sedr.familyties.adapters.inbound.web.response;

import java.util.UUID;

import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class RelationshipResponse {
    UUID id;
    UUID fromPersonId;
    UUID toPersonId;
    String type;
}
