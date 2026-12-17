@SCRUM-171
Feature: Register vehicles for a client and a hub
  As a platform admin
  I want to register new vehicles and assign them to a client and a hub
  So that they can be booked and send telemetry

  Background:
    Given I log in with the role "admin"
    And the client "Municipality Alpha" is registered
    And the hub "HORTA" of the client "Municipality Alpha" with capacity 2 exists

  Scenario: An admin registers an e-bike with its identifier, model, client and hub
    When I register the e-bike "EB-100" with the model "City 2" of the client "Municipality Alpha" at the hub "HORTA"
    Then the vehicle "EB-100" is registered with the type e-bike, the model "City 2" and the hub "HORTA"

  Scenario: The identifier is stored in upper case
    When I register the e-scooter "es-7" with the model "Scoot 1" of the client "Municipality Alpha" at the hub "HORTA"
    Then the vehicle "ES-7" is registered with the type e-scooter, the model "Scoot 1" and the hub "HORTA"

  Scenario: A duplicate identifier is refused
    Given the e-bike "EB-100" is registered at the hub "HORTA" of the client "Municipality Alpha"
    When I register the e-scooter "eb-100" with the model "Scoot 1" of the client "Municipality Alpha" at the hub "HORTA"
    Then the request is refused with status 409 and the message "A vehicle with this identifier already exists"

  Scenario: An identifier with invalid characters is refused
    When I register the e-bike "EB 100!" with the model "City 2" of the client "Municipality Alpha" at the hub "HORTA"
    Then the request is refused as invalid with a message

  Scenario: A new vehicle is not bookable before its first telemetry reading
    When I register the e-bike "EB-100" with the model "City 2" of the client "Municipality Alpha" at the hub "HORTA"
    Then the vehicle "EB-100" is unavailable with 0% battery and no reading yet

  Scenario: The first valid telemetry reading makes the new vehicle available
    Given the e-bike "EB-100" is registered at the hub "HORTA" of the client "Municipality Alpha"
    When a reading arrives for the vehicle "EB-100" with 80% battery
    Then the vehicle "EB-100" is available with 80% battery

  Scenario: A vehicle cannot be registered for an unknown client
    When I register the e-bike "EB-100" with the model "City 2" of an unknown client at the hub "HORTA"
    Then the request is refused with status 400 and the message "Unknown client"

  Scenario: A vehicle cannot be registered at an unknown hub
    When I register the e-bike "EB-100" with the model "City 2" of the client "Municipality Alpha" at the hub "NOWHERE"
    Then the request is refused with status 400 and the message "Unknown hub"

  Scenario: A vehicle cannot be registered at a hub of another client
    Given the client "Tourism Beta" is registered
    When I register the e-bike "EB-100" with the model "City 2" of the client "Tourism Beta" at the hub "HORTA"
    Then the request is refused with status 400 and the message "The hub belongs to another client"

  @BR12
  Scenario: A vehicle cannot be added to a full hub
    Given the e-bike "EB-100" is registered at the hub "HORTA" of the client "Municipality Alpha"
    And the e-bike "EB-101" is registered at the hub "HORTA" of the client "Municipality Alpha"
    When I register the e-bike "EB-102" with the model "City 2" of the client "Municipality Alpha" at the hub "HORTA"
    Then the request is refused with status 409 and the message "The hub has no free space"

  Scenario: A client manager cannot register vehicles
    Given I log in with the role "client manager"
    When I register the e-bike "EB-100" with the model "City 2" of the client "Municipality Alpha" at the hub "HORTA"
    Then the access is refused with status 403
