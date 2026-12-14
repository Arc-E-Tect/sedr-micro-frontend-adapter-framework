Feature: Microservice health
  As a user of Family Ties
  I want to see whether the service behind the application is healthy
  So that I know whether the application can be used

  Scenario: The health of a running service is shown
    When I open the system page
    Then the microservice health is shown as "UP"
