@SCRUM-179
Feature: Take the open tickets by deadline
  As a field technician
  I want to see the open tickets ordered by deadline and take one
  So that I fix the most urgent vehicles first

  Background:
    Given a hub "Horta" at 38.5, -28.6
    And a hub "Sintra" of another client at 38.8, -9.4
    And I am logged in as a technician

  Scenario: The open tickets are listed with the least time left first and show what the technician needs
    Given an available e-bike with 80% battery at "Horta"
    And an available e-scooter with 80% battery at "Sintra"
    And the e-bike at "Horta" has an open minor ticket due in 10 hours
    And the e-scooter at "Sintra" has an open blocking ticket due in 2 hours
    When I list the open tickets as a technician
    Then the tickets are listed in this order, each with the client of its vehicle:
      | e-scooter | Sintra |
      | e-bike    | Horta  |
    And the ticket of the e-scooter at "Sintra" shows its vehicle, its hub, the fault "BRAKE" and about 120 minutes left

  Scenario: Tickets past their deadline or due within 4 hours are highlighted
    Given an available e-bike with 80% battery at "Horta"
    And an available e-scooter with 80% battery at "Horta"
    And an available e-bike with 80% battery at "Sintra"
    And the e-bike at "Horta" has an open blocking ticket that was due 1 hour ago
    And the e-scooter at "Horta" has an open blocking ticket due in 3 hours
    And the e-bike at "Sintra" has an open minor ticket due in 10 hours
    When I list the open tickets as a technician
    Then the ticket of the e-bike at "Horta" is highlighted as overdue
    And the ticket of the e-scooter at "Horta" is highlighted as due soon
    And the ticket of the e-bike at "Sintra" is not highlighted

  Scenario: A technician takes an open ticket and the list shows who is working on it
    Given an available e-bike with 80% battery at "Horta"
    And the e-bike at "Horta" has an open minor ticket due in 10 hours
    When I take the ticket of the e-bike at "Horta"
    Then the ticket of the e-bike at "Horta" is assigned to me

  Scenario: A ticket that another technician is working on cannot be taken
    Given an available e-bike with 80% battery at "Horta"
    And the e-bike at "Horta" has an open minor ticket due in 10 hours
    And the ticket of the e-bike at "Horta" is assigned to a technician named "Ana"
    When I take the ticket of the e-bike at "Horta"
    Then taking the ticket is refused with "The ticket is already assigned."
    And the ticket of the e-bike at "Horta" is still assigned to "Ana"
