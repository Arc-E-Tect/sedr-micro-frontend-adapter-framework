Feature: Manage persons
  As a user of Family Ties
  I want to add, find and delete persons
  So that I can keep track of the members of a family

  Scenario: Add a person
    When I add the person "Alice" "Brown"
    Then I see the confirmation "Added: Alice Brown"

  Scenario: A person who already exists is not added twice
    Given the person "Jane" "Doe" exists
    When I add the person "Jane" "Doe"
    Then I see an error message

  Scenario: Find persons by last name
    Given the person "John" "Smith" exists
    And the person "Jane" "Smith" exists
    When I search for persons with the last name "Smith"
    Then the persons found include "John Smith"
    And the persons found include "Jane Smith"

  @known-defect @issue-42
  Scenario: Nobody is found for an unknown last name
    When I search for persons with the last name "Ghost"
    Then I am told that no persons were found for "Ghost"

  Scenario: Delete a person
    Given the person "Alice" "Brown" exists
    When I delete the person "Alice" "Brown"
    Then I see the confirmation "Person deleted successfully."
