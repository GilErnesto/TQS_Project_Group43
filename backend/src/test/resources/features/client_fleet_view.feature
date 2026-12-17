@SCRUM-176
Feature: A client manager sees the vehicles and hubs of the organisation
  As a client manager
  I want to see the vehicles and hubs of my organisation
  So that I know what fleet the organisation is paying for

  Background:
    Given a hub "Horta" at 38.5, -28.6
    And a hub "Pena" of another client at 38.6, -28.6
    And an available e-bike with 80% battery at "Horta"
    And a retired e-scooter with 50% battery at "Horta"
    And an available e-scooter with 60% battery at "Pena"
    And I am logged in as a client manager of the client of "Horta"

  Scenario: The manager sees each vehicle with its state, hub and battery
    When I open the vehicles of my organisation
    Then the list shows the e-bike at "Horta" as available with 80% battery at its hub

  Scenario: Retired vehicles stay on the list
    When I open the vehicles of my organisation
    Then the list shows the e-scooter at "Horta" as retired with 50% battery at its hub

  Scenario: The manager sees the hubs with their capacity and the vehicles that are not retired
    When I open the hubs of my organisation
    Then the list shows the hub "Horta" with capacity 20 and 1 vehicle

  Scenario: The manager does not see the vehicles and hubs of another organisation
    When I open the vehicles of my organisation
    Then the list shows the e-bike at "Horta" but not the e-scooter at "Pena"
    When I open the hubs of my organisation
    Then the list shows the hub "Horta" but not "Pena"

  Scenario: The manager cannot change a vehicle
    When I try to change the state of the e-bike at "Horta" to maintenance
    Then the change is refused
    And the state of the e-bike at "Horta" is available
