@SCRUM-170
Feature: Register a client organisation
  As a platform admin
  I want to register a client organisation
  So that its hubs, vehicles, rules and data are kept apart from other clients

  Background:
    Given I log in with the role "admin"

  Scenario: An admin registers a client with a name, a type and its SLA targets
    When I create the client "Municipality Alpha" of the type MUNICIPALITY with the SLA targets 95% availability and 90% tickets closed within the SLA and a commission of 10%
    Then the client "Municipality Alpha" is registered with the type MUNICIPALITY and the SLA targets 95% and 90%
    And the history of the client "Municipality Alpha" records CREATED

  Scenario Outline: The client type is one of the three allowed
    When I create the client "Client <type>" of the type <type> with the SLA targets 95% availability and 90% tickets closed within the SLA and a commission of 10%
    Then the client "Client <type>" is registered with the type <type> and the SLA targets 95% and 90%

    Examples:
      | type            |
      | MUNICIPALITY    |
      | PARISH_COUNCIL  |
      | TOURISM_COMPANY |

  Scenario: A type that is not allowed is refused
    When I create the client "Municipality Alpha" of the type SCHOOL with the SLA targets 95% availability and 90% tickets closed within the SLA and a commission of 10%
    Then the request is refused as invalid with a message

  Scenario: SLA targets above 100% are refused
    When I create the client "Municipality Alpha" of the type MUNICIPALITY with the SLA targets 101% availability and 90% tickets closed within the SLA and a commission of 10%
    Then the request is refused as invalid

  Scenario: Two active clients cannot have the same name
    Given the client "Municipality Alpha" is registered
    When I create the client "municipality ALPHA" of the type PARISH_COUNCIL with the SLA targets 95% availability and 90% tickets closed within the SLA and a commission of 10%
    Then the request is refused with status 409 and the message "A client with this name already exists"

  Scenario: An admin changes the name and the SLA targets of a client
    Given the client "Municipality Alpha" is registered
    When I change the client "Municipality Alpha" to the name "Municipality Beta" and the SLA targets 97% availability and 92% tickets closed within the SLA
    Then the client "Municipality Beta" is registered with the type MUNICIPALITY and the SLA targets 97% and 92%
    And the history of the client "Municipality Beta" records UPDATED

  Scenario: A client without hubs, vehicles or bookings can be removed
    Given the client "Municipality Alpha" is registered
    When I remove the client "Municipality Alpha"
    Then the removal is accepted
    And the client "Municipality Alpha" is no longer listed
    And the history of the client "Municipality Alpha" records REMOVED

  Scenario: A client with hubs cannot be removed
    Given the client "Municipality Alpha" is registered
    And the client "Municipality Alpha" has a hub
    When I remove the client "Municipality Alpha"
    Then the request is refused with status 409 and the message "The client still has hubs, vehicles or active bookings"
    And the client "Municipality Alpha" is registered with the type MUNICIPALITY and the SLA targets 95% and 90%

  Scenario: A client with vehicles cannot be removed
    Given the client "Municipality Alpha" is registered
    And the client "Municipality Alpha" has a vehicle
    When I remove the client "Municipality Alpha"
    Then the request is refused with status 409 and the message "The client still has hubs, vehicles or active bookings"

  Scenario: Removing a client deactivates its client managers
    Given the client "Municipality Alpha" is registered
    And the client "Municipality Alpha" has a manager "carla@example.com" with the password "segura123"
    When I remove the client "Municipality Alpha"
    Then "carla@example.com" cannot log in with the password "segura123"

  Scenario: A client manager cannot register clients
    Given I log in with the role "client manager"
    When I create the client "Municipality Alpha" of the type MUNICIPALITY with the SLA targets 95% availability and 90% tickets closed within the SLA and a commission of 10%
    Then the access is refused with status 403
