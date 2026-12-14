package com.arc_e_tect.book.sedr.familyties.application.domain.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import com.arc_e_tect.book.sedr.familyties.application.common.ConflictException;
import com.arc_e_tect.book.sedr.familyties.application.common.NotFoundException;
import com.arc_e_tect.book.sedr.familyties.application.domain.model.Person;
import com.arc_e_tect.book.sedr.familyties.application.domain.model.Relationship;
import com.arc_e_tect.book.sedr.familyties.application.domain.model.RelationshipType;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.FamilyQueryUseCase;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.PersonCommandUseCase;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.RelationshipCommandUseCase;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.RelationshipQueryUseCase;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.command.AddPersonCommand;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.command.AddRelationshipCommand;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.command.DeletePersonCommand;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.query.FindFamilyMembersQuery;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.query.FindRelationsQuery;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.result.PersonResult;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.result.RelationshipResult;
import com.arc_e_tect.book.sedr.familyties.application.port.outbound.PersonRepositoryPort;
import com.arc_e_tect.book.sedr.familyties.application.port.outbound.RelationshipRepositoryPort;

public class FamilyTiesService implements PersonCommandUseCase, FamilyQueryUseCase, RelationshipCommandUseCase, RelationshipQueryUseCase {

    private final PersonRepositoryPort personRepository;
    private final RelationshipRepositoryPort relationshipRepository;

    public FamilyTiesService(PersonRepositoryPort personRepository, RelationshipRepositoryPort relationshipRepository) {
        this.personRepository = Objects.requireNonNull(personRepository, "personRepository");
        this.relationshipRepository = Objects.requireNonNull(relationshipRepository, "relationshipRepository");
    }

    @Override
    public PersonResult addPerson(AddPersonCommand command) {
        String firstName = command.firstName();
        String lastName = command.lastName();
        personRepository.findByFirstAndLastName(firstName, lastName)
                .ifPresent(existing -> { throw new ConflictException("Person already exists: " + firstName + " " + lastName); });
        Person person = Person.createNew(firstName, lastName);
        return toResult(personRepository.save(person));
    }

    @Override
    public void deletePerson(DeletePersonCommand command) {
        String firstName = command.firstName();
        String lastName = command.lastName();
        Person person = personRepository.findByFirstAndLastName(firstName, lastName)
                .orElseThrow(() -> new NotFoundException("Person not found: " + firstName + " " + lastName));
        personRepository.delete(person);
    }

    @Override
    public List<PersonResult> getFamilyMembers(FindFamilyMembersQuery query) {
        int boundedSize = Math.min(Math.max(query.size(), 1), 10);
        int normalizedPage = Math.max(query.page(), 0);
        return personRepository.findByLastName(query.lastName(), normalizedPage, boundedSize).stream()
                .map(FamilyTiesService::toResult)
                .collect(Collectors.toList());
    }

    @Override
    public RelationshipResult addRelationship(AddRelationshipCommand command) {
        RelationshipType type = RelationshipType.fromName(command.type());
        Person from = getPersonByName(command.fromFirstName(), command.fromLastName());
        Person to = getPersonByName(command.toFirstName(), command.toLastName());

        if (relationshipRepository.existsBetween(from.getId(), to.getId(), type)) {
            throw new ConflictException("Relationship already exists");
        }

        enforceConstraints(type, to.getId(), from.getId());

        Relationship relationship = Relationship.createNew(from.getId(), to.getId(), type);
        return toResult(relationshipRepository.save(relationship));
    }

    @Override
    public List<PersonResult> findRelations(FindRelationsQuery query) {
        String lastName = query.lastName();
        RelationshipType type = RelationshipType.fromName(query.type());
        List<Person> subjects = personRepository.findByLastName(lastName, 0, 100);
        if (subjects.isEmpty()) {
            throw new NotFoundException("No persons with last name: " + lastName);
        }

        List<Person> related = new ArrayList<>();
        for (Person subject : subjects) {
            List<Relationship> outgoing = relationshipRepository.findByFromPersonId(subject.getId());
            outgoing.stream()
                    .filter(r -> r.getType() == type)
                    .map(r -> personRepository.findById(r.getToPersonId()))
                    .flatMap(Optional::stream)
                    .forEach(related::add);

            List<Relationship> incoming = relationshipRepository.findByToPersonId(subject.getId());
            incoming.stream()
                    .filter(r -> r.getType() == type)
                    .map(r -> personRepository.findById(r.getFromPersonId()))
                    .flatMap(Optional::stream)
                    .forEach(related::add);
        }

        return related.stream()
                .distinct()
                .map(FamilyTiesService::toResult)
                .collect(Collectors.toList());
    }

    private static PersonResult toResult(Person person) {
        return new PersonResult(person.getId(), person.getFirstName(), person.getLastName());
    }

    private static RelationshipResult toResult(Relationship relationship) {
        return new RelationshipResult(relationship.getId(), relationship.getFromPersonId(),
                relationship.getToPersonId(), relationship.getType().name());
    }

    private Person getPersonByName(String firstName, String lastName) {
        return personRepository.findByFirstAndLastName(firstName, lastName)
                .orElseThrow(() -> new NotFoundException("Person not found: " + firstName + " " + lastName));
    }

    private void enforceConstraints(RelationshipType type, UUID targetPersonId, UUID sourcePersonId) {
        switch (type) {
            case PARENT -> ensureLimit(targetPersonId, RelationshipType.PARENT, 2, "A person can have at most two parents");
            case GRANDPARENT -> ensureLimit(targetPersonId, RelationshipType.GRANDPARENT, 4, "A person can have at most four grandparents");
            case SPOUSE -> ensureSpouseLimit(targetPersonId, sourcePersonId);
            // No default case needed - all RelationshipType enum values are handled
        }
    }

    private void ensureLimit(UUID personId, RelationshipType type, int max, String message) {
        long current = relationshipRepository.countByToPersonIdAndType(personId, type);
        if (current >= max) {
            throw new ConflictException(message);
        }
    }

    private void ensureSpouseLimit(UUID targetPersonId, UUID sourcePersonId) {
        if (relationshipRepository.hasRelationshipOfType(targetPersonId, RelationshipType.SPOUSE)
                || relationshipRepository.hasRelationshipOfType(sourcePersonId, RelationshipType.SPOUSE)) {
            throw new ConflictException("A person can only have one spouse");
        }
    }
}
