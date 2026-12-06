@SCRUM-178
Feature: Follow and reassign the tickets of every client
  As a platform admin
  I want to see the tickets of all clients that are close to or past their deadline, and reassign them
  So that repairs stay within the SLA even when a technician is unavailable

  Background:
    Given a hub "Horta" at 38.5, -28.6
    And a hub "Sintra" of another client at 38.8, -9.4

  Scenario: The open tickets of every client are listed with the least time left first
    Given I am logged in as an admin
    And an available e-bike with 80% battery at "Horta"
    And an available e-scooter with 80% battery at "Sintra"
    And the e-bike at "Horta" has an open minor ticket due in 10 hours
    And the e-scooter at "Sintra" has an open blocking ticket due in 2 hours
    When I list the open tickets of all clients
    Then the tickets are listed in this order, each with the client of its vehicle:
      | e-scooter | Sintra |
      | e-bike    | Horta  |

  Scenario: Tickets past their deadline or due within 4 hours are highlighted
    Given I am logged in as an admin
    And an available e-bike with 80% battery at "Horta"
    And an available e-scooter with 80% battery at "Horta"
    And an available e-bike with 80% battery at "Sintra"
    And the e-bike at "Horta" has an open blocking ticket that was due 1 hour ago
    And the e-scooter at "Horta" has an open blocking ticket due in 3 hours
    And the e-bike at "Sintra" has an open minor ticket due in 10 hours
    When I list the open tickets of all clients
    Then the ticket of the e-bike at "Horta" is highlighted as overdue
    And the ticket of the e-scooter at "Horta" is highlighted as due soon
    And the ticket of the e-bike at "Sintra" is not highlighted

  Scenario: An admin reassigns a ticket and the change is recorded with the author and the time
    Given I am logged in as a technician
    And an available e-bike with 80% battery at "Horta"
    And I opened a blocking ticket for the e-bike at "Horta" with the fault "BRAKE"
    And a technician named "Ana"
    And I am logged in as an admin
    When I reassign the ticket of the e-bike at "Horta" to "Ana"
    Then the ticket of the e-bike at "Horta" is assigned to "Ana"
    And the history of the ticket of the e-bike at "Horta" shows that I assigned it to "Ana" just now

  Scenario: A ticket cannot be reassigned to an account that is not a technician
    Given an available e-bike with 80% battery at "Horta"
    And the e-bike at "Horta" has an open minor ticket due in 10 hours
    And a user named "Uma"
    And I am logged in as an admin
    When I reassign the ticket of the e-bike at "Horta" to "Uma"
    Then the reassignment is refused with "The account is not a technician."
    And the ticket of the e-bike at "Horta" has no assignment history
