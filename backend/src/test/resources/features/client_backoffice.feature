@SCRUM-160
Feature: Client manager backoffice limited to the own organisation
  As a client manager
  I want a backoffice that shows only the data of my organisation
  So that I can manage the service without seeing other clients' information

  Background:
    Given a hub "Horta" at 38.5, -28.6
    And a hub "Pena" of another client at 38.6, -28.4
    And an available e-bike with 80% battery at "Horta"
    And an available e-scooter with 60% battery at "Pena"
    And I am logged in as a client manager of the client of "Horta"

  Scenario: A client manager sees only the vehicles of the own organisation
    When I open the vehicles of my organisation
    Then the list shows the e-bike at "Horta" but not the e-scooter at "Pena"

  Scenario: A client manager sees only the hubs of the own organisation
    When I open the hubs of my organisation
    Then the list shows the hub "Horta" but not "Pena"

  Scenario: A client manager opens a vehicle of the own organisation
    When I open the e-bike at "Horta" in the backoffice
    Then the backoffice answers with status 200
    And the vehicle is shown at the hub "Horta"

  Scenario: A client manager cannot open a vehicle of another organisation
    When I open the e-scooter at "Pena" in the backoffice
    Then the backoffice answers with status 404

  Scenario: A client manager cannot open a hub of another organisation
    When I open the hub "Pena" in the backoffice
    Then the backoffice answers with status 404

  Scenario: A client manager approves a resident request of the own organisation
    Given a resident request of "Ana Lopes" for the client of "Horta" is pending
    When I approve the resident request of "Ana Lopes"
    Then the resident request of "Ana Lopes" is APPROVED
    And the users of my organisation include "Ana Lopes"

  Scenario: A client manager rejects a resident request of the own organisation
    Given a resident request of "Ana Lopes" for the client of "Horta" is pending
    When I reject the resident request of "Ana Lopes"
    Then the resident request of "Ana Lopes" is REJECTED

  Scenario: A resident request already decided cannot be decided again
    Given a resident request of "Ana Lopes" for the client of "Horta" is pending
    And I approve the resident request of "Ana Lopes"
    When I reject the resident request of "Ana Lopes"
    Then the backoffice answers with status 409
    And the resident request of "Ana Lopes" is APPROVED

  Scenario: A client manager cannot decide a resident request of another organisation
    Given a resident request of "Rui Costa" for the client of "Pena" is pending
    When I approve the resident request of "Rui Costa"
    Then the backoffice answers with status 404
    And the resident request of "Rui Costa" is PENDING
