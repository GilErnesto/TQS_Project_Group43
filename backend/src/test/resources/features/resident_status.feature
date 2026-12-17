@SCRUM-159
Feature: Resident status of a user
  As a resident
  I want to register as a resident of a client
  So that I can use the vehicles and the rules of use that the client reserves for residents

  Background:
    Given a hub "Horta" at 38.5, -28.6
    And an available e-bike with 80% battery at "Horta"
    And an available e-scooter with 80% battery at "Horta"
    And the client of "Horta" lets tourists use only e-bikes
    And the client of "Horta" lets residents use only e-scooters
    And I am logged in as a user

  @BR9
  Scenario: A user requests resident status for a client
    When I request resident status for the client of "Horta"
    Then the resident request is created
    And my resident request for the client of "Horta" is pending

  @BR9
  Scenario: A pending resident is treated as a tourist
    Given I have a pending resident request for the client of "Horta"
    When I look at the vehicles of the client of "Horta"
    Then I see only e-bikes

  @BR9
  Scenario: An approved resident sees the vehicles reserved for residents
    Given I am an approved resident of the client of "Horta"
    When I look at the vehicles of the client of "Horta"
    Then I see only e-scooters

  @BR9
  Scenario: Residence approved for one client does not apply to another client
    Given a hub "Sintra" of another client at 38.8, -9.4
    And an available e-bike with 80% battery at "Sintra"
    And an available e-scooter with 80% battery at "Sintra"
    And the client of "Sintra" lets tourists use only e-bikes
    And the client of "Sintra" lets residents use only e-scooters
    And I am an approved resident of the client of "Horta"
    When I look at the vehicles of the client of "Sintra"
    Then I see only e-bikes

  Scenario: A second request while the first is pending is refused
    Given I have a pending resident request for the client of "Horta"
    When I request resident status for the client of "Horta"
    Then the request is refused with status 409 and a message containing "already pending or approved"

  Scenario: A user whose request was rejected can ask again
    Given my resident request for the client of "Horta" was rejected
    When I request resident status for the client of "Horta"
    Then the resident request is created
    And my resident request for the client of "Horta" is pending

  Scenario: Resident status cannot be requested for a client that does not exist
    When I request resident status for a client that does not exist
    Then the request is refused with status 400 and a message containing "Unknown client"
