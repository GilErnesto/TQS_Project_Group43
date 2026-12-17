@SCRUM-174
Feature: Move vehicles between hubs and retire vehicles
  As a platform admin
  I want to move vehicles between hubs and retire damaged vehicles
  So that availability is balanced and the fleet stays safe

  Background:
    Given I log in with the role "admin"
    And a hub "Horta" with capacity 1 at 38.5, -28.6
    And a hub "Feteira" with capacity 5 at 38.6, -28.6
    And an available e-bike with 80% battery at "Horta"

  Scenario: A vehicle moves to a hub with free space
    When I move the e-bike at "Horta" to "Feteira"
    Then the e-bike that was at "Horta" is now at the hub "Feteira"
    And the history of the e-bike at "Horta" shows a manual change from AVAILABLE to AVAILABLE by me

  Scenario: A vehicle cannot move to a full hub
    Given a hub "Lagoa" with capacity 1 at 38.7, -28.6
    And an available e-scooter with 80% battery at "Lagoa"
    When I move the e-bike at "Horta" to "Lagoa"
    Then the request is refused with status 409 and the message "The hub has no free space"

  Scenario: A vehicle cannot move to the hub where it already is
    When I move the e-bike at "Horta" to "Horta"
    Then the request is refused with status 409 and the message "The vehicle is already at this hub"

  Scenario: A vehicle cannot move to a hub that does not exist
    When I move the e-bike at "Horta" to a hub that does not exist
    Then the request is refused with status 400 and the message "Unknown hub"

  Scenario: A vehicle cannot be moved to a hub of another client
    Given a hub "Lagoa" of another client at 38.7, -28.6
    When I move the e-bike at "Horta" to "Lagoa"
    Then the request is refused with status 409 and the message "A vehicle can only be moved to a hub of its own client"
    And the e-bike that was at "Horta" is now at the hub "Horta"

  Scenario Outline: A vehicle that is <state> cannot be moved
    Given a <state> e-scooter with 80% battery at "Horta"
    When I move the e-scooter at "Horta" to "Feteira"
    Then the request is refused with status 409 and the message "<message>"

    Examples:
      | state    | message                          |
      | reserved | A RESERVED vehicle cannot be moved |
      | in-use   | A IN_USE vehicle cannot be moved   |

  Scenario: A retired vehicle keeps its history and cannot be brought back
    Given the e-bike at "Horta" has an ended trip in its history
    When I retire the e-bike at "Horta"
    Then the state of the e-bike at "Horta" is retired
    And the trip of the e-bike at "Horta" is still recorded
    And the history of the e-bike at "Horta" shows a manual change from AVAILABLE to RETIRED by me
    When I change the state of the e-bike at "Horta" to available
    Then the request is refused with status 409 and the message "A vehicle cannot go from RETIRED to AVAILABLE by hand"

  Scenario Outline: Manual state changes that follow the vehicle lifecycle are accepted
    Given a <state> e-scooter with 80% battery at "Horta"
    When I change the state of the e-scooter at "Horta" to <target>
    Then the change is accepted
    And the state of the e-scooter at "Horta" is <target>

    Examples:
      | state       | target      |
      | available   | maintenance |
      | available   | retired     |
      | unavailable | maintenance |
      | maintenance | available   |
      | maintenance | retired     |

  Scenario Outline: Manual state changes that break the vehicle lifecycle are refused
    Given a <state> e-scooter with 80% battery at "Horta"
    When I change the state of the e-scooter at "Horta" to <target>
    Then the request is refused with status 409 and the message "<message>"
    And the state of the e-scooter at "Horta" is <state>

    Examples:
      | state    | target      | message                                                   |
      | reserved | maintenance | A vehicle cannot go from RESERVED to MAINTENANCE by hand  |
      | in-use   | retired     | A vehicle cannot go from IN_USE to RETIRED by hand        |
      | retired  | available   | A vehicle cannot go from RETIRED to AVAILABLE by hand     |

  Scenario: A vehicle taken out of maintenance with a low battery is not bookable
    Given a maintenance e-scooter with 10% battery at "Horta"
    When I change the state of the e-scooter at "Horta" to available
    Then the state of the e-scooter at "Horta" is unavailable

  Scenario: An admin returns a vehicle from maintenance and its open ticket is closed
    Given a maintenance e-scooter with 80% battery at "Horta"
    And the e-scooter at "Horta" has an open blocking ticket due in 24 hours
    When I change the state of the e-scooter at "Horta" to available
    Then the change is accepted
    And the state of the e-scooter at "Horta" is available
    And the open ticket of the e-scooter at "Horta" is closed

  Scenario: An admin retires a vehicle that has an open ticket and the ticket is closed
    Given an available e-scooter with 80% battery at "Horta"
    And the e-scooter at "Horta" has an open minor ticket due in 72 hours
    When I retire the e-scooter at "Horta"
    Then the state of the e-scooter at "Horta" is retired
    And the open ticket of the e-scooter at "Horta" is closed

  Scenario: A client manager cannot move or retire vehicles
    Given I log in with the role "client manager"
    When I retire the e-bike at "Horta"
    Then the access is refused with status 403
