@SCRUM-47
Feature: Hubs on a map
  As a tourist
  I want to see the hubs on a map with the number of available vehicles at each one
  So that I can find the closest hub without knowing the area

  Background:
    Given I am logged in as a user

  Scenario: The map shows every hub with its available vehicles by type
    Given a hub "Horta" at 38.5, -28.6
    And a hub "Feteira" at 38.6, -28.6
    And an available e-bike with 80% battery at "Horta"
    And an available e-bike with 55% battery at "Horta"
    And an available e-scooter with 90% battery at "Horta"
    When I open the hub map
    Then the map shows these hubs:
      | hub     | e-bikes | e-scooters |
      | Horta   | 2       | 1          |
      | Feteira | 0       | 0          |

  @BR1
  Scenario: Only vehicles that can be used now are counted
    Given a hub "Horta" at 38.5, -28.6
    And an available e-bike with 80% battery at "Horta"
    And an available e-bike with 19% battery at "Horta"
    And a reserved e-bike with 90% battery at "Horta"
    And an in-use e-scooter with 70% battery at "Horta"
    And a maintenance e-scooter with 95% battery at "Horta"
    When I open the hub map
    Then the map shows these hubs:
      | hub   | e-bikes | e-scooters |
      | Horta | 1       | 0          |

  @BR9
  Scenario: A tourist is not counted vehicles that are only for residents
    Given a hub "Pena" of another client at 38.6, -28.6
    And the client of "Pena" lets tourists use only e-bikes
    And an available e-bike with 80% battery at "Pena"
    And an available e-scooter with 80% battery at "Pena"
    When I open the hub map
    Then the map shows these hubs:
      | hub  | e-bikes | e-scooters |
      | Pena | 1       | 0          |

  Scenario: Selecting a hub shows its available vehicles and their battery levels
    Given a hub "Horta" at 38.5, -28.6
    And an available e-bike with 80% battery at "Horta"
    And an available e-scooter with 45% battery at "Horta"
    When I open the hub map
    And I select the hub "Horta" on the map
    Then the results show exactly:
      | hub   | type      | battery |
      | Horta | e-bike    | 80      |
      | Horta | e-scooter | 45      |

  Scenario: The map can be limited to the hubs of one client
    Given a hub "Horta" at 38.5, -28.6
    And a hub "Pena" of another client at 38.6, -28.6
    When I open the hub map of the client of "Horta"
    Then the map shows the hub "Horta" but not "Pena"
