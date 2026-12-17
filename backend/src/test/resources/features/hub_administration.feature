@SCRUM-172
Feature: Create and edit hubs
  As a platform admin
  I want to create and edit hubs with their location and capacity
  So that users know where they can pick up and return vehicles

  Background:
    Given I log in with the role "admin"
    And the client "Municipality Alpha" is registered

  @BR12
  Scenario: An admin creates a hub with its code, location, capacity and client
    When I create the hub "HORTA" of the client "Municipality Alpha" with capacity 2 at 38.5, -28.6
    Then the hub "HORTA" has capacity 2 at 38.5, -28.6
    And the history of the hub "HORTA" records CREATED

  Scenario: An admin changes the location and the capacity of a hub
    Given the hub "HORTA" of the client "Municipality Alpha" with capacity 2 exists
    When I change the hub "HORTA" to capacity 5 at 38.6, -28.7
    Then the hub "HORTA" has capacity 5 at 38.6, -28.7
    And the history of the hub "HORTA" records UPDATED

  Scenario: A hub can only be created for an existing client
    When I create the hub "HORTA" of an unknown client with capacity 2 at 38.5, -28.6
    Then the request is refused with status 400 and the message "Unknown client"

  Scenario: A hub code is never used twice
    Given the hub "HORTA" of the client "Municipality Alpha" with capacity 2 exists
    When I create the hub "horta" of the client "Municipality Alpha" with capacity 3 at 38.7, -28.6
    Then the request is refused with status 409 and the message "A hub with this code already exists"

  Scenario: A capacity below 1 is refused
    When I create the hub "HORTA" of the client "Municipality Alpha" with capacity 0 at 38.5, -28.6
    Then the request is refused as invalid with a message

  @BR12
  Scenario: The capacity cannot be lowered below the vehicles at the hub
    Given the hub "HORTA" of the client "Municipality Alpha" with capacity 2 exists
    And the e-bike "EB-100" is registered at the hub "HORTA" of the client "Municipality Alpha"
    And the e-bike "EB-101" is registered at the hub "HORTA" of the client "Municipality Alpha"
    When I change the hub "HORTA" to capacity 1 at 38.5, -28.6
    Then the request is refused with status 409 and the message "The capacity cannot be lower than the vehicles at the hub"

  @BR12
  Scenario: A hub with vehicles cannot be removed
    Given the hub "HORTA" of the client "Municipality Alpha" with capacity 2 exists
    And the e-bike "EB-100" is registered at the hub "HORTA" of the client "Municipality Alpha"
    When I remove the hub "HORTA"
    Then the request is refused with status 409 and the message "The hub still has vehicles or active bookings"

  @BR12
  Scenario: A hub with no vehicles and no active bookings can be removed
    Given the hub "FETEIRA" of the client "Municipality Alpha" with capacity 2 exists
    When I remove the hub "FETEIRA"
    Then the removal is accepted
    And the hub "FETEIRA" no longer exists
    And the history of the hub "FETEIRA" records REMOVED

  Scenario: The code of a removed hub cannot be reused
    Given the hub "FETEIRA" of the client "Municipality Alpha" with capacity 2 exists
    And I remove the hub "FETEIRA"
    When I create the hub "FETEIRA" of the client "Municipality Alpha" with capacity 2 at 38.5, -28.6
    Then the request is refused with status 409 and the message "A hub with this code already exists"

  Scenario: A client manager cannot create hubs
    Given I log in with the role "client manager"
    When I create the hub "HORTA" of the client "Municipality Alpha" with capacity 2 at 38.5, -28.6
    Then the access is refused with status 403
