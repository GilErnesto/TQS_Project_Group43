@SCRUM-44
Feature: Client dashboard with usage KPIs
  As a client manager
  I want to see the main usage KPIs of my organisation
  So that I can report on the service without asking PenedoMove for reports

  Background:
    Given a hub "Horta" at 38.5, -28.6
    And a hub "Sintra" of another client at 38.8, -9.4
    And an available e-bike with 80% battery at "Horta"
    And an available e-scooter with 80% battery at "Horta"
    And an available e-scooter with 80% battery at "Sintra"
    And I am logged in as a client manager of the client of "Horta"
    And the e-bike at "Horta" rode 30 minutes on 2026-12-07 at 10:00
    And the e-bike at "Horta" rode 30 minutes on 2026-12-07 at 12:00
    And the e-bike at "Horta" rode 30 minutes on 2026-12-07 at 14:00
    And the e-scooter at "Horta" rode 20 minutes on 2026-12-07 at 11:00

  Scenario: The dashboard shows trips and time of use per hub and per type of vehicle
    When I open the KPIs of the day containing 2026-12-07
    Then the KPIs show 4 trips and 110 minutes of use in total
    And the KPIs show 4 trips and 110 minutes of use at the hub "Horta"
    And the KPIs show 3 trips and 90 minutes of use for e-bikes
    And the KPIs show 1 trip and 20 minutes of use for e-scooters

  Scenario: The utilization rate is shown per hub and per type of vehicle
    When I open the KPIs of the day containing 2026-12-07
    Then the utilization rate of the hub "Horta" is above 0 and at most 1
    And the utilization rate of e-bikes is above 0 and at most 1
    And the utilization rate of e-scooters is above 0 and at most 1

  Scenario Outline: KPIs can be filtered by day, week and month
    When I open the KPIs of the <period> containing 2026-12-07
    Then the KPIs show 4 trips and 110 minutes of use in total

    Examples:
      | period |
      | day    |
      | week   |
      | month  |

  Scenario: A day without trips shows zeros
    When I open the KPIs of the day containing 2026-12-08
    Then the KPIs show 0 trips and 0 minutes of use in total
    And the KPIs show 0 trips and 0 minutes of use at the hub "Horta"

  Scenario: Trips of another organisation are not counted
    Given the e-scooter at "Sintra" rode 15 minutes on 2026-12-07 at 10:00
    When I open the KPIs of the day containing 2026-12-07
    Then the KPIs show 4 trips and 110 minutes of use in total
    And the KPIs show 1 trip and 20 minutes of use for e-scooters

  Scenario: An unknown period is refused
    When I open the KPIs of the year containing 2026-12-07
    Then the request is refused as invalid
