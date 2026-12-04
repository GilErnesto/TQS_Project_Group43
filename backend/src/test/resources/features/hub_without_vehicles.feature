@SCRUM-43
Feature: Hub without available vehicles
  As a tourist
  I want to be told clearly when a hub has no vehicles available
  So that I can look for one at another hub instead of waiting

  Background:
    Given I am logged in as a user

  Scenario: The nearest hubs with vehicles of the same type are suggested
    Given a hub "Horta" at 38.5, -28.6
    And a hub "Feteira" at 38.6, -28.6
    And a hub "Castelo" at 38.7, -28.6
    And a hub "Cedros" at 38.8, -28.6
    And a hub "Capelo" at 38.9, -28.6
    And an available e-bike with 80% battery at "Horta"
    And an available e-scooter with 80% battery at "Capelo"
    And an available e-scooter with 80% battery at "Cedros"
    And an available e-scooter with 80% battery at "Feteira"
    And an available e-scooter with 80% battery at "Castelo"
    When I search for available e-scooters at "Horta"
    Then no vehicles are found
    When I ask for suggestions of other hubs
    Then the hubs are listed nearest first:
      | hub     | distance km |
      | Feteira | 11          |
      | Castelo | 22          |
      | Cedros  | 33          |

  Scenario: A hub with vehicles of another type only is not suggested
    Given a hub "Horta" at 38.5, -28.6
    And a hub "Feteira" at 38.55, -28.6
    And a hub "Castelo" at 38.7, -28.6
    And an available e-bike with 80% battery at "Feteira"
    And an available e-scooter with 80% battery at "Castelo"
    When I search for available e-scooters at "Horta"
    Then no vehicles are found
    When I ask for suggestions of other hubs
    Then the hubs are listed nearest first:
      | hub     | distance km |
      | Castelo | 22          |

  Scenario: With the user's location, suggestions are sorted from where the user is
    Given a hub "Horta" at 38.5, -28.6
    And a hub "Feteira" at 38.6, -28.6
    And a hub "Castelo" at 38.7, -28.6
    And a hub "Cedros" at 38.8, -28.6
    And an available e-scooter with 80% battery at "Feteira"
    And an available e-scooter with 80% battery at "Castelo"
    And an available e-scooter with 80% battery at "Cedros"
    And my location is 38.8, -28.6
    When I search for available e-scooters at "Horta"
    Then no vehicles are found
    When I ask for suggestions of other hubs
    Then the hubs are listed nearest first:
      | hub     | distance km |
      | Cedros  | 0           |
      | Castelo | 11          |
      | Feteira | 22          |

  @BR9
  Scenario: A tourist is not sent to a hub whose vehicles of that type are only for residents
    Given a hub "Horta" at 38.5, -28.6
    And a hub "Pena" of another client at 38.6, -28.6
    And a hub "Castelo" at 38.7, -28.6
    And the client of "Pena" lets tourists use only e-bikes
    And an available e-scooter with 80% battery at "Pena"
    And an available e-scooter with 80% battery at "Castelo"
    When I search for available e-scooters at "Horta"
    Then no vehicles are found
    When I ask for suggestions of other hubs
    Then the hubs are listed nearest first:
      | hub     | distance km |
      | Castelo | 22          |
