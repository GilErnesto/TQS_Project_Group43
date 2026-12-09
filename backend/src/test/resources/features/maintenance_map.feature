@SCRUM-148
Feature: Maintenance map
  As a field technician
  I want to see on a map the location of vehicles with reported faults
  So that I can plan my route in the field and repair them within the SLA deadline

  Background:
    Given a hub "Horta" at 38.5, -28.6
    And I am logged in as a technician

  Scenario: The map shows a faulty vehicle at its last known position with the type of fault
    Given a maintenance e-bike with 15% battery at "Horta"
    And the e-bike at "Horta" last reported its position at 38.51, -28.61
    And the e-bike at "Horta" reported the fault "MOTOR"
    When I open the maintenance map
    Then the map shows the e-bike at "Horta" at 38.51, -28.61 with the fault "MOTOR"
    And the e-bike at "Horta" has no ticket on the map yet

  Scenario: Selecting a vehicle shows its open ticket and SLA deadline
    Given a maintenance e-scooter with 80% battery at "Horta"
    And the e-scooter at "Horta" has an open blocking ticket due in 5 hours
    When I open the maintenance map
    Then the e-scooter at "Horta" on the map shows its open ticket with the fault "BRAKE" and about 300 minutes left

  Scenario: A vehicle that never reported its position is shown at its hub
    Given a maintenance e-bike with 80% battery at "Horta"
    When I open the maintenance map
    Then the map shows the e-bike at "Horta" at 38.5, -28.6

  Scenario: Vehicles that are not in maintenance are not on the map
    Given an available e-bike with 80% battery at "Horta"
    And an in-use e-scooter with 80% battery at "Horta"
    When I open the maintenance map
    Then the e-bike at "Horta" is not on the map
    And the e-scooter at "Horta" is not on the map
