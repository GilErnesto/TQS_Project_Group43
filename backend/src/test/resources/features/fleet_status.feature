@SCRUM-173
Feature: Fleet status in one place
  As a platform admin
  I want to see the status of the whole fleet in one place
  So that I know at all times which vehicles need attention

  Background:
    Given I log in with the role "admin"
    And a hub "Horta" at 38.5, -28.6
    And a hub "Pena" of another client at 38.6, -28.6
    And an available e-bike with 80% battery at "Horta"
    And a maintenance e-scooter with 60% battery at "Pena"
    And the e-bike at "Horta" sent its last reading 3 minutes ago
    And the e-scooter at "Pena" sent its last reading 3 minutes ago

  Scenario: The fleet list shows state, battery, hub, client and time of the last reading
    When I open the fleet list
    Then the fleet list shows the e-bike at "Horta" as available with 80% battery, at its hub, with its client and its last reading
    And the fleet list shows the e-scooter at "Pena" as maintenance with 60% battery, at its hub, with its client and its last reading

  Scenario Outline: The fleet list can be filtered by <filter>
    When I open the fleet list filtered by <filter> "<value>"
    Then the fleet list includes the <shown> but not the <hidden>

    Examples:
      | filter | value       | shown                  | hidden                 |
      | state  | maintenance | e-scooter at "Pena"    | e-bike at "Horta"      |
      | hub    | Pena        | e-scooter at "Pena"    | e-bike at "Horta"      |
      | client | Horta       | e-bike at "Horta"      | e-scooter at "Pena"    |
      | type   | e-scooter   | e-scooter at "Pena"    | e-bike at "Horta"      |

  Scenario: A vehicle without a reading for more than 10 minutes is highlighted
    Given the e-bike at "Horta" sent its last reading 11 minutes ago
    When I open the fleet list
    Then the e-bike at "Horta" is highlighted as without telemetry
    And the e-scooter at "Pena" is not highlighted as without telemetry

  Scenario: A vehicle that reported 9 minutes ago is not highlighted
    Given the e-bike at "Horta" sent its last reading 9 minutes ago
    When I open the fleet list
    Then the e-bike at "Horta" is not highlighted as without telemetry

  Scenario: A vehicle that never reported is highlighted
    Given an available e-scooter with 80% battery at "Horta"
    When I open the fleet list
    Then the e-scooter at "Horta" is highlighted as without telemetry

  Scenario: A retired vehicle is never highlighted
    Given a retired e-scooter with 80% battery at "Horta"
    When I open the fleet list
    Then the e-scooter at "Horta" is not highlighted as without telemetry

  Scenario: A client manager cannot open the fleet list
    Given I log in with the role "client manager"
    When I open the fleet list
    Then the access is refused with status 403
