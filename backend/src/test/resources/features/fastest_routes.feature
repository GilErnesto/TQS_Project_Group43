@SCRUM-155
Feature: Fastest routes
  As a resident who commutes daily
  I want to see the fastest route in the app when I book a vehicle
  So that I reach my destination in the shortest possible time

  Background:
    Given I am logged in as a user
    And a hub "Horta" at 38.50, -28.60
    And a hub "Feteira" at 38.52, -28.60

  Scenario: A longer flat route comes before a shorter steep one
    Given an available e-bike with 80% battery at "Horta"
    And an approved path from "Horta" to "Feteira" that climbs 10%
    And an approved path from "Horta" to "Feteira" through 38.51, -28.59
    When I ask for the fastest routes for the e-bike at "Horta" to 38.521, -28.600
    Then I am offered exactly these routes, in this order:
      | ends at | metres | minutes |
      | Feteira | 2823   | 9       |
      | Feteira | 2220   | 14      |

  Scenario: The route ends at the hub closest to the destination
    Given a hub "Pilar" at 38.50, -28.62
    And an available e-bike with 80% battery at "Horta"
    And an approved path from "Horta" to "Pilar"
    And an approved path from "Horta" to "Feteira"
    When I ask for the fastest routes for the e-bike at "Horta" to 38.521, -28.600
    Then I am offered exactly these routes, in this order:
      | ends at | metres | minutes |
      | Feteira | 2220   | 7       |

  Scenario: A path that is not approved is not suggested
    Given an available e-bike with 80% battery at "Horta"
    And a path that is not approved from "Horta" to "Feteira"
    When I ask for the fastest routes for the e-bike at "Horta" to 38.521, -28.600
    Then 0 fastest routes are suggested

  Scenario Outline: The battery must be enough with a safety margin of 5%
    Given an available e-bike with <battery>% battery at "Horta"
    And an approved path from "Horta" to "Feteira" that climbs 10%
    When I ask for the fastest routes for the e-bike at "Horta" to 38.521, -28.600
    Then <routes> fastest routes are suggested

    Examples: the route uses 16%
      | battery | routes |
      | 21      | 1      |
      | 20      | 0      |

  Scenario Outline: The estimated time must fit the maximum duration set by the client
    Given an available e-bike with 80% battery at "Horta"
    And the client of "Horta" allows trips of at most <maximum> minutes
    And an approved path from "Horta" to "Feteira"
    When I ask for the fastest routes for the e-bike at "Horta" to 38.521, -28.600
    Then <routes> fastest routes are suggested

    Examples: the route takes 7 minutes
      | maximum | routes |
      | 7       | 1      |
      | 6       | 0      |
