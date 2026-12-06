@SCRUM-42
Feature: Search for available vehicles as a resident
  As a resident
  I want to search for available vehicles at the hub in my village
  So that I can book one the evening before an early shift

  Background:
    Given I am logged in as a user
    And a hub "Pena" at 38.5, -28.6
    And a hub "Lousa" of another client at 38.6, -28.6

  Scenario Outline: Choosing a hub shows its available vehicles of the chosen type
    Given an available e-bike with 80% battery at "Pena"
    And an available e-scooter with 70% battery at "Pena"
    And an available e-bike with 60% battery at "Lousa"
    And an available e-scooter with 50% battery at "Lousa"
    When I search for available <type>s at "Pena"
    Then the results show exactly:
      | hub  | type   | battery   |
      | Pena | <type> | <battery> |

    Examples:
      | type      | battery |
      | e-bike    | 80      |
      | e-scooter | 70      |

  @BR9
  Scenario: An approved resident of the client sees the vehicles reserved for residents
    Given the client of "Pena" lets tourists use only e-bikes
    And an available e-bike with 80% battery at "Pena"
    And an available e-scooter with 70% battery at "Pena"
    And I am an approved resident of the client of "Pena"
    When I search for available vehicles at "Pena"
    Then the results show exactly:
      | hub  | type      | battery |
      | Pena | e-bike    | 80      |
      | Pena | e-scooter | 70      |

  @BR9
  Scenario: A tourist does not see the vehicles reserved for residents
    Given the client of "Pena" lets tourists use only e-bikes
    And an available e-bike with 80% battery at "Pena"
    And an available e-scooter with 70% battery at "Pena"
    When I search for available vehicles at "Pena"
    Then the results show exactly:
      | hub  | type   | battery |
      | Pena | e-bike | 80      |

  @BR9
  Scenario: A resident whose request is still pending is treated as a tourist
    Given the client of "Pena" lets tourists use only e-bikes
    And an available e-bike with 80% battery at "Pena"
    And an available e-scooter with 70% battery at "Pena"
    And I have a pending resident request for the client of "Pena"
    When I search for available vehicles at "Pena"
    Then the results show exactly:
      | hub  | type   | battery |
      | Pena | e-bike | 80      |

  @BR9
  Scenario: Being a resident of another client does not unlock this client's vehicles
    Given the client of "Pena" lets tourists use only e-bikes
    And an available e-bike with 80% battery at "Pena"
    And an available e-scooter with 70% battery at "Pena"
    And I am an approved resident of the client of "Lousa"
    When I search for available vehicles at "Pena"
    Then the results show exactly:
      | hub  | type   | battery |
      | Pena | e-bike | 80      |

  Scenario: Vehicles that are reserved or in use are not shown
    Given an available e-bike with 80% battery at "Pena"
    And a reserved e-bike with 90% battery at "Pena"
    And an in-use e-bike with 95% battery at "Pena"
    When I search for available vehicles at "Pena"
    Then the results show exactly:
      | hub  | type   | battery |
      | Pena | e-bike | 80      |
