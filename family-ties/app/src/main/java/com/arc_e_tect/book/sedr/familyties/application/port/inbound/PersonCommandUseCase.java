package com.arc_e_tect.book.sedr.familyties.application.port.inbound;

import com.arc_e_tect.book.sedr.familyties.application.port.inbound.command.AddPersonCommand;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.command.DeletePersonCommand;
import com.arc_e_tect.book.sedr.familyties.application.port.inbound.result.PersonResult;

public interface PersonCommandUseCase {
    PersonResult addPerson(AddPersonCommand command);
    void deletePerson(DeletePersonCommand command);
}
