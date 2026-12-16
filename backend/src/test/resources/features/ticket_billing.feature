@SCRUM-181
Feature: Mark a repair as free or charged
  As a platform admin
  I want to record whether a repair is free or charged
  So that damage caused by misuse can be charged according to the terms of use

  Background:
    Given a hub "Horta" at 38.5, -28.6
    And I am logged in as an admin
    And an available e-bike with 80% battery at "Horta"

  Scenario: A closed ticket is free until the admin decides otherwise
    Given the e-bike at "Horta" has a ticket opened 2 days ago that was closed 1 day ago
    Then the ticket of the e-bike at "Horta" is free and linked to no trip

  Scenario: A charged repair is linked to the last trip of the vehicle and its user
    Given a user named "Maria" rode the e-bike at "Horta" 5 days ago
    And a user named "João" rode the e-bike at "Horta" 3 days ago
    And a user named "Ana" rode the e-bike at "Horta" 1 day ago
    And the e-bike at "Horta" has a ticket opened 2 days ago that was closed 1 day ago
    When I mark the ticket of the e-bike at "Horta" as charged
    Then the ticket of the e-bike at "Horta" is charged to the trip of "João"

  Scenario: The admin can mark a charged repair as free again
    Given a user named "Maria" rode the e-bike at "Horta" 3 days ago
    And the e-bike at "Horta" has a ticket opened 2 days ago that was closed 1 day ago
    And I mark the ticket of the e-bike at "Horta" as charged
    When I mark the ticket of the e-bike at "Horta" as free
    Then the ticket of the e-bike at "Horta" is free and linked to no trip

  Scenario: A ticket that is not closed cannot be marked
    Given the e-bike at "Horta" has an open minor ticket due in 10 hours
    When I mark the ticket of the e-bike at "Horta" as charged
    Then marking the ticket is refused with "Only a closed ticket can be marked free or charged."

  Scenario: A repair cannot be charged when the vehicle had no trip before the ticket was opened
    Given a user named "Ana" rode the e-bike at "Horta" 1 day ago
    And the e-bike at "Horta" has a ticket opened 2 days ago that was closed 1 day ago
    When I mark the ticket of the e-bike at "Horta" as charged
    Then marking the ticket is refused with "The vehicle has no trip before this ticket, so the repair cannot be charged."
    And the ticket of the e-bike at "Horta" is free and linked to no trip
