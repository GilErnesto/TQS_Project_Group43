@SCRUM-156
Feature: The vehicle state follows the telemetry
  As a field technician
  I want the vehicle state to update from the telemetry readings
  So that I know which vehicles can be used without checking them in person

  Background:
    Given a hub "Horta" at 38.5, -28.6

  @BR14
  Scenario Outline: The battery level decides if an available vehicle can be booked
    Given an available e-bike with 80% battery at "Horta"
    When the e-bike at "Horta" reports <battery>% battery
    Then the state of the e-bike at "Horta" is <state>

    Examples:
      | battery | state       |
      | 19      | unavailable |
      | 20      | available   |
      | 100     | available   |

  @BR14
  Scenario: A battery of 20% makes an unavailable vehicle available again
    Given an unavailable e-bike with 19% battery at "Horta"
    When the e-bike at "Horta" reports 20% battery
    Then the state of the e-bike at "Horta" is available

  @BR14
  Scenario: A reserved vehicle with a low battery becomes unavailable
    Given a reserved e-scooter with 50% battery at "Horta"
    When the e-scooter at "Horta" reports 10% battery
    Then the state of the e-scooter at "Horta" is unavailable

  @BR14
  Scenario: A reported fault moves the vehicle to maintenance
    Given an available e-bike with 80% battery at "Horta"
    When the e-bike at "Horta" reports the fault "BRAKE"
    Then the state of the e-bike at "Horta" is maintenance

  @BR14
  Scenario: A vehicle in maintenance stays there when the readings are good again
    Given a maintenance e-bike with 30% battery at "Horta"
    When the e-bike at "Horta" reports 90% battery
    Then the state of the e-bike at "Horta" is maintenance

  @BR14
  Scenario: A vehicle in use ignores a low battery
    Given an in-use e-scooter with 70% battery at "Horta"
    When the e-scooter at "Horta" reports 10% battery
    Then the state of the e-scooter at "Horta" is in-use

  @BR14
  Scenario: A retired vehicle never changes state
    Given a retired e-bike with 80% battery at "Horta"
    When the e-bike at "Horta" reports the fault "MOTOR"
    Then the state of the e-bike at "Horta" is retired

  Scenario: Every reading of a known vehicle is kept in the telemetry history
    Given an available e-bike with 80% battery at "Horta"
    When the e-bike at "Horta" reports 90% battery
    And the e-bike at "Horta" reports 85% battery
    Then the telemetry history of the e-bike at "Horta" has 2 readings

  Scenario: A reading that reports a full hub does not move the vehicle
    Given a full hub "Cheio" at 38.5, -28.6
    And an available e-bike with 80% battery at "Horta"
    When the e-bike at "Horta" reports a position at the hub "Cheio"
    Then the e-bike at "Horta" stays at the hub "Horta"

  Scenario: The position history is no longer linked to the user when the trip ends
    Given I am logged in as a user
    And I have a payment method
    And an available e-bike with 80% battery at "Horta"
    And I have booked the e-bike at "Horta"
    And I have started my trip at "Horta"
    When the e-bike at "Horta" reports 80% battery
    And the e-bike at "Horta" reports 79% battery
    Then 2 telemetry readings of the e-bike at "Horta" are linked to a trip
    When I end my trip at "Horta" after 30 minutes
    Then no telemetry reading of the e-bike at "Horta" is linked to a trip
    And the telemetry history of the e-bike at "Horta" has 2 readings

  Scenario: A reading from an unknown vehicle is rejected and logged
    When a reading arrives from a vehicle that does not exist
    Then the reading is rejected and logged
