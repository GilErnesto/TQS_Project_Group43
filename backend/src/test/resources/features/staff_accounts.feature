@SCRUM-162
Feature: Accounts for client managers and technicians created by an admin
  As a platform admin
  I want to create accounts for client managers and technicians
  So that each client and each technician can start working without self-registration

  Background:
    Given I log in with the role "admin"
    And the client "Municipality Alpha" exists

  Scenario: An admin creates a client manager account linked to one client
    When I create a client manager account for "carla@example.com" linked to the client "Municipality Alpha"
    Then the account is created and the response shows no password
    And an email to set the password is sent to "carla@example.com"
    And the account "carla@example.com" is linked to the client "Municipality Alpha"

  Scenario: An admin creates a technician account without a client
    When I create a technician account for "tiago@example.com"
    Then the account is created and the response shows no password
    And an email to set the password is sent to "tiago@example.com"
    And the account "tiago@example.com" is linked to no client

  Scenario: The new account cannot log in until the password is set
    Given I create a technician account for "tiago@example.com"
    Then "tiago@example.com" cannot log in with the password "segura123"
    When "tiago@example.com" sets the password "segura123" with the emailed link
    Then the password is set
    And "tiago@example.com" can log in with the password "segura123"

  Scenario: The password link works only once
    Given I create a technician account for "tiago@example.com"
    And "tiago@example.com" sets the password "segura123" with the emailed link
    When "tiago@example.com" sets the password "outra-palavra" with the emailed link
    Then the request is refused with status 410 and the message "The password setup link has expired or was already used"
    And "tiago@example.com" can log in with the password "segura123"

  Scenario: A client manager must be linked to a client
    When I create a client manager account for "carla@example.com" without a client
    Then the request is refused with status 400 and the message "A client manager must be linked to a client"

  Scenario: A technician cannot belong to a client
    When I create a technician account for "tiago@example.com" linked to the client "Municipality Alpha"
    Then the request is refused with status 400 and the message "A technician cannot belong to a client"

  Scenario: An email that is already registered is refused
    Given I create a technician account for "tiago@example.com"
    When I create a technician account for "tiago@example.com"
    Then the request is refused with status 409 and the message "The email tiago@example.com is already registered"

  Scenario: Only an admin can create accounts
    Given I log in with the role "client manager"
    When I create a technician account for "tiago@example.com"
    Then the access is refused with status 403

  Scenario: A deactivated account can no longer log in
    Given I create a technician account for "tiago@example.com"
    And "tiago@example.com" sets the password "segura123" with the emailed link
    When I deactivate the account "tiago@example.com"
    Then "tiago@example.com" cannot log in with the password "segura123"

  Scenario: An admin cannot deactivate their own account
    When I deactivate my own account
    Then the request is refused with status 409 and the message "An admin cannot deactivate their own account"
