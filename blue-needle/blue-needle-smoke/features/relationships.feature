Feature: Manage relationships
  As a user of Family Ties
  I want to record and find relationships between persons
  So that I can see how the members of a family are related

  Background:
    Given the person "John" "Smith" exists
    And the person "Jane" "Smith" exists

  @known-defect @issue-43
  Scenario: Add a relationship
    When I record that "John" "Smith" is the "parent" of "Jane" "Smith"
    Then I see the relationship "John Smith" "parent" "Jane Smith" confirmed

  Scenario: Find relations by type and last name
    Given "John" "Smith" is the "parent" of "Jane" "Smith"
    When I search for "parent" relations with the last name "Smith"
    Then at least one related person is listed

  Scenario: Nobody is related for an unknown last name
    When I search for "parent" relations with the last name "Ghost"
    Then I am told that no "parent" relations were found for "Ghost"
