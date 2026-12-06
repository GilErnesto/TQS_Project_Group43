@SCRUM-177
Feature: Open a maintenance ticket
  As a field technician
  I want to open a maintenance ticket for a faulty vehicle
  So that the repair is tracked and has a clear deadline

  Background:
    Given I am logged in as a technician
    And a hub "Horta" at 38.5, -28.6

  Scenario: A ticket opened by hand for a vehicle that cannot be used is due in 24 hours
    Given an available e-bike with 80% battery at "Horta"
    When I open a blocking ticket for the e-bike at "Horta" with the fault "BRAKE"
    Then the ticket is open for the e-bike at "Horta" with the fault "BRAKE"
    And the ticket is due 24 hours after it was opened
    And the e-bike at "Horta" is in maintenance

  Scenario: A ticket opened from a fault alert for a minor fault is due in 72 hours
    Given an available e-scooter with 80% battery at "Horta"
    And the e-scooter at "Horta" reports the fault "LIGHT"
    When I open a minor ticket from the alert of the e-scooter at "Horta"
    Then the ticket is open for the e-scooter at "Horta" with the fault "LIGHT"
    And the ticket is due 72 hours after it was opened
    And the alert of the e-scooter at "Horta" is no longer open

  Scenario: A second ticket for the same vehicle is refused
    Given an available e-bike with 80% battery at "Horta"
    And I opened a blocking ticket for the e-bike at "Horta" with the fault "BRAKE"
    When I open a minor ticket for the e-bike at "Horta" with the fault "LIGHT"
    Then the ticket is refused because the e-bike already has the first ticket open

  Scenario: While the ticket is open, a reading without a fault does not make the vehicle available
    Given an available e-bike with 80% battery at "Horta"
    And I opened a blocking ticket for the e-bike at "Horta" with the fault "BRAKE"
    When the e-bike at "Horta" reports 90% battery
    Then the e-bike at "Horta" is in maintenance
