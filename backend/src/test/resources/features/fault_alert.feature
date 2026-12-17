@SCRUM-157
Feature: Alert a technician when the telemetry reports a fault
  As a field technician
  I want to be alerted when a vehicle reports a fault
  So that I can open a maintenance ticket and repair it within the SLA deadline

  Background:
    Given I am logged in as a technician
    And a hub "Horta" at 38.5, -28.6
    And an available e-bike with 80% battery at "Horta"

  Scenario: The alert shows the vehicle, the hub, the fault and the time of the reading
    When the e-bike at "Horta" reports the fault "BRAKE"
    Then the open alerts show the e-bike at "Horta" with the fault "BRAKE" and the time of the reading

  Scenario: A fault that keeps being reported raises a single alert
    When the e-bike at "Horta" reports the fault "BRAKE"
    And the e-bike at "Horta" reports the fault "BRAKE"
    Then the technician sees 1 open alert for the e-bike at "Horta"

  Scenario: A vehicle without a fault has no alert
    When the e-bike at "Horta" reports 90% battery
    Then the technician sees 0 open alerts for the e-bike at "Horta"

  Scenario: A maintenance ticket is opened directly from the alert
    Given the e-bike at "Horta" reports the fault "BRAKE"
    When I open a blocking ticket from the alert of the e-bike at "Horta"
    Then the ticket is open for the e-bike at "Horta" with the fault "BRAKE"
    And the alert of the e-bike at "Horta" is no longer open

  Scenario: A ticket opened by hand also closes the alert
    Given the e-bike at "Horta" reports the fault "BRAKE"
    When I open a blocking ticket for the e-bike at "Horta" with the fault "BRAKE"
    Then the technician sees 0 open alerts for the e-bike at "Horta"

  Scenario: The vehicle stays out of use until the ticket is closed
    Given the e-bike at "Horta" reports the fault "BRAKE"
    And I open a blocking ticket from the alert of the e-bike at "Horta"
    When the e-bike at "Horta" reports 90% battery
    Then the state of the e-bike at "Horta" is maintenance
    When I take the ticket of the e-bike at "Horta"
    And I close the ticket of the e-bike at "Horta" with the repair "Replaced the brake pads" and the cause "Wear"
    Then the state of the e-bike at "Horta" is available
