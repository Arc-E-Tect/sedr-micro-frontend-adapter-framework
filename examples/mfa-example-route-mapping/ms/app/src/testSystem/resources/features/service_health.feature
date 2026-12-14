Feature: Report Service Health
  As an operator of the Family Ties service
  I want to see whether the service is up
  So that I can tell a running service from a failing one

  @SunnyFlow
  Scenario: A running service reports that it is up
    When I ask Family Ties for its health
    Then Family Ties reports its health as "UP"
