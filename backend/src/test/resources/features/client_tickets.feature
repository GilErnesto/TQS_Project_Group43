@SCRUM-182
Feature: See the maintenance tickets of my organisation
  As a client manager
  I want to see the maintenance tickets of my organisation's vehicles
  So that I know which vehicles are out of service and whether repairs meet the agreed SLA

  Background:
    Given a hub "Horta" at 38.5, -28.6
    And a hub "Praia" at 38.6, -28.7
    And a hub "Sintra" of another client at 38.8, -9.4
    And I am logged in as a client manager of the client of "Horta"

  Scenario: The tickets show their state, their deadline and whether they were closed within the SLA
    Given a maintenance e-bike with 80% battery at "Horta"
    And a maintenance e-scooter with 80% battery at "Horta"
    And an available e-bike with 80% battery at "Praia"
    And an available e-scooter with 80% battery at "Praia"
    And the e-bike at "Horta" has an open minor ticket due in 10 hours
    And the e-scooter at "Horta" has an open blocking ticket due in 5 hours
    And the ticket of the e-scooter at "Horta" is assigned to a technician named "Ana"
    And the e-bike at "Praia" has a ticket due 5 hours ago that was closed 8 hours ago
    And the e-scooter at "Praia" has a ticket due 8 hours ago that was closed 5 hours ago
    When I list the tickets of my organisation
    Then the ticket of the e-bike at "Horta" is listed as open
    And the ticket of the e-bike at "Horta" shows no SLA result yet
    And the ticket of the e-scooter at "Horta" is listed as assigned
    And the ticket of the e-bike at "Praia" is listed as closed within the SLA
    And the ticket of the e-scooter at "Praia" is listed as closed after the SLA deadline

  Scenario: The tickets of another organisation's vehicles are not shown
    Given a maintenance e-bike with 80% battery at "Horta"
    And a maintenance e-bike with 80% battery at "Sintra"
    And the e-bike at "Horta" has an open minor ticket due in 10 hours
    And the e-bike at "Sintra" has an open minor ticket due in 10 hours
    When I list the tickets of my organisation
    Then the ticket of the e-bike at "Horta" is listed as open
    And the ticket of the e-bike at "Sintra" is not listed

  Scenario: The manager can list only the tickets that keep a vehicle out of service
    Given a maintenance e-bike with 80% battery at "Horta"
    And an available e-scooter with 80% battery at "Horta"
    And the e-bike at "Horta" has an open minor ticket due in 10 hours
    And the e-scooter at "Horta" has a ticket due 5 hours ago that was closed 8 hours ago
    When I list the open tickets of my organisation
    Then the ticket of the e-bike at "Horta" is listed as open
    And the ticket of the e-scooter at "Horta" is not listed

  Scenario: A closed ticket shows what was repaired and the cause of the damage
    Given an available e-scooter with 80% battery at "Praia"
    And the e-scooter at "Praia" has a ticket due 5 hours ago that was closed 8 hours ago
    And the closed ticket of the e-scooter at "Praia" records the repair "Replaced the lamp" and the cause "Worn out by use"
    When I open the ticket of the e-scooter at "Praia"
    Then the ticket shows the repair "Replaced the lamp" and the cause "Worn out by use"

  Scenario: The ticket of another organisation's vehicle cannot be opened
    Given a maintenance e-bike with 80% battery at "Sintra"
    And the e-bike at "Sintra" has an open minor ticket due in 10 hours
    When I open the ticket of the e-bike at "Sintra"
    Then the ticket is not found

  Scenario: The manager cannot change a ticket
    Given a maintenance e-bike with 80% battery at "Horta"
    And the e-bike at "Horta" has an open minor ticket due in 10 hours
    When I try to change the ticket of the e-bike at "Horta"
    Then changing the ticket is not allowed
