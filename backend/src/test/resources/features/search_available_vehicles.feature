@SCRUM-41
Feature: Search for available vehicles
  As a tourist
  I want to search for available vehicles at the hubs near me
  So that I can quickly find an e-bike to reach the viewpoints

  Background:
    Given I am logged in as a user

  @BR1
  Scenario: Only available vehicles with at least the minimum battery are offered
    Given a hub "Horta" at 38.5, -28.6
    And an available e-bike with 80% battery at "Horta"
    And an available e-bike with 20% battery at "Horta"
    And an available e-bike with 19% battery at "Horta"
    And a reserved e-bike with 90% battery at "Horta"
    And a maintenance e-bike with 95% battery at "Horta"
    When I search for available vehicles at "Horta"
    Then the results show exactly:
      | hub   | type   | battery |
      | Horta | e-bike | 80      |
      | Horta | e-bike | 20      |

  Scenario: Results can be filtered by hub and by type of vehicle
    Given a hub "Horta" at 38.5, -28.6
    And a hub "Feteira" at 38.6, -28.6
    And an available e-bike with 70% battery at "Horta"
    And an available e-scooter with 60% battery at "Horta"
    And an available e-bike with 50% battery at "Feteira"
    And an available e-scooter with 40% battery at "Feteira"
    When I search for available e-scooters at "Feteira"
    Then the results show exactly:
      | hub     | type      | battery |
      | Feteira | e-scooter | 40      |

  Scenario: Each result shows the vehicle type, the hub and the battery of the latest reading
    Given a hub "Horta" at 38.5, -28.6
    And an available e-scooter with 90% battery at "Horta"
    And the e-scooter at "Horta" reports 65% battery
    When I search for available vehicles at "Horta"
    Then the results show exactly:
      | hub   | type      | battery |
      | Horta | e-scooter | 65      |

  Scenario: With the user's location, hubs are sorted from the nearest to the farthest
    Given a hub "Far" at 38.7, -28.6
    And a hub "Near" at 38.5, -28.6
    And a hub "Middle" at 38.6, -28.6
    And an available e-bike with 80% battery at "Far"
    And an available e-bike with 80% battery at "Near"
    And an available e-bike with 80% battery at "Middle"
    And my location is 38.5, -28.6
    When I search for available vehicles
    Then the hubs are listed nearest first:
      | hub    | distance km |
      | Near   | 0           |
      | Middle | 11          |
      | Far    | 22          |

  Scenario: Without the user's location, hubs show no distance
    Given a hub "Horta" at 38.5, -28.6
    And a hub "Feteira" at 38.6, -28.6
    And an available e-bike with 80% battery at "Horta"
    And an available e-bike with 80% battery at "Feteira"
    When I search for available vehicles
    Then the results include the hubs "Horta" and "Feteira"
    And no hub shows a distance

  Scenario: A location without a longitude is rejected
    Given only my latitude 38.5 is known
    When I search for available vehicles
    Then the search is rejected with the message "Both lat and lon are needed to sort hubs by distance"
