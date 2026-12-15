package com.arc_e_tect.book.sedr.familyties.adapters.inbound.web;

import com.arc_e_tect.book.sedr.familyties.application.common.NotFoundException;
import com.arc_e_tect.book.sedr.familyties.adapters.inbound.web.request.RelationshipRequest;
import com.arc_e_tect.book.sedr.familyties.adapters.inbound.web.response.PersonResponse;
import com.arc_e_tect.book.sedr.familyties.adapters.inbound.web.response.RelationshipResponse;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.RelationshipCommandUseCase;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.RelationshipQueryUseCase;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.command.AddRelationshipCommand;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.query.FindRelationsQuery;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.result.PersonResult;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.result.RelationshipResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/v1/familyties/relationships")
@Validated
public class RelationshipController {

    private final RelationshipCommandUseCase commandUseCase;
    private final RelationshipQueryUseCase queryUseCase;

    public RelationshipController(RelationshipCommandUseCase commandUseCase, RelationshipQueryUseCase queryUseCase) {
        this.commandUseCase = commandUseCase;
        this.queryUseCase = queryUseCase;
    }

    @PostMapping
    public ResponseEntity<RelationshipResponse> addRelationship(@RequestBody @Valid RelationshipRequest request) {
        RelationshipResult created = commandUseCase.addRelationship(new AddRelationshipCommand(
                request.getFromFirstName(),
                request.getFromLastName(),
                request.getToFirstName(),
                request.getToLastName(),
                request.getType()
        ));
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(created));
    }

    @GetMapping("/{type}/lastnames/{lastName}")
    public ResponseEntity<List<PersonResponse>> findRelations(@PathVariable("type") @Pattern(regexp = "^[a-z]+$") String type,
                                                              @PathVariable("lastName") @Pattern(regexp = "^[a-zA-Z0-9\\s'-]+$") String lastName) {
        List<PersonResult> related = queryUseCase.findRelations(new FindRelationsQuery(lastName, type));
        if (related.isEmpty()) {
            throw new NotFoundException("No " + type + " relations for last name: " + lastName);
        }
        return ResponseEntity.ok(related.stream().map(this::toResponse).collect(Collectors.toList()));
    }

    private PersonResponse toResponse(PersonResult person) {
        return PersonResponse.builder()
                .id(person.id())
                .firstName(person.firstName())
                .lastName(person.lastName())
                .build();
    }

    // The API names relationship types in lowercase.
    private RelationshipResponse toResponse(RelationshipResult relationship) {
        return RelationshipResponse.builder()
                .id(relationship.id())
                .fromPersonId(relationship.fromPersonId())
                .toPersonId(relationship.toPersonId())
                .type(relationship.type().toLowerCase(Locale.ROOT))
                .build();
    }
}
