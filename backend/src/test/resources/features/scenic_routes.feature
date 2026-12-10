@SCRUM-154
Feature: Scenic routes
  As a tourist
  I want to see scenic routes in the app when I book a vehicle
  So that I can enjoy the landscape at my own pace instead of rushing to my destination

  Background:
    Given I am logged in as a user
    And a hub "Horta" at 38.50, -28.60
    And a hub "Feteira" at 38.52, -28.60

  Scenario: Routes are ranked by what there is to see and not by travel time
    Given an available e-bike with 80% battery at "Horta"
    And the client of "Horta" allows trips of at most 20 minutes
    And an approved path from "Horta" to "Feteira"
    And an approved path from "Horta" to "Feteira" through 38.51, -28.59
    And a point of interest "Moinho" at 38.505, -28.60
    And a viewpoint "Miradouro" at 38.51, -28.59
    And a point of interest "Fonte" at 38.515, -28.595
    When I ask for scenic routes for the e-bike at "Horta"
    Then I am suggested exactly these routes, in this order:
      | ends at | points of interest | minutes |
      | Feteira | Miradouro, Fonte   | 15      |
      | Feteira | Moinho             | 12      |

  Scenario: A path that is not approved is not suggested
    Given an available e-bike with 80% battery at "Horta"
    And a path that is not approved from "Horta" to "Feteira"
    And a viewpoint "Miradouro" at 38.51, -28.60
    When I ask for scenic routes for the e-bike at "Horta"
    Then no scenic route is suggested

  Scenario Outline: The battery must be enough with a safety margin of 5%
    Given an available e-bike with <battery>% battery at "Horta"
    And an approved path from "Horta" to "Feteira" that climbs 10%
    And a viewpoint "Miradouro" at 38.51, -28.60
    When I ask for scenic routes for the e-bike at "Horta"
    Then <routes> scenic routes are suggested

    Examples: the route uses 16%
      | battery | routes |
      | 21      | 1      |
      | 20      | 0      |

  Scenario Outline: The estimated time must fit the maximum duration set by the client
    Given an available e-bike with 80% battery at "Horta"
    And the client of "Horta" allows trips of at most <maximum> minutes
    And an approved path from "Horta" to "Feteira"
    And a viewpoint "Miradouro" at 38.51, -28.60
    When I ask for scenic routes for the e-bike at "Horta"
    Then <routes> scenic routes are suggested

    Examples: the route takes 12 minutes
      | maximum | routes |
      | 12      | 1      |
      | 11      | 0      |

  Scenario: A path that does not reach a hub is not suggested
    Given an available e-bike with 80% battery at "Horta"
    And an approved path from "Horta" to nowhere at 38.50, -28.62
    And a viewpoint "Miradouro" at 38.50, -28.61
    When I ask for scenic routes for the e-bike at "Horta"
    Then no scenic route is suggested

  Scenario: The hub of another client is not a place to end the trip
    Given a hub "Pena" of another client at 38.50, -28.62
    And an available e-bike with 80% battery at "Horta"
    And an approved path from "Horta" to "Pena"
    And a viewpoint "Miradouro" at 38.50, -28.61
    When I ask for scenic routes for the e-bike at "Horta"
    Then no scenic route is suggested
