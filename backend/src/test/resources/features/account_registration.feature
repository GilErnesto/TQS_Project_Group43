@SCRUM-158
Feature: Self-registration of a tourist
  As a tourist
  I want to create an account quickly with my email and a password
  So that I can book a vehicle without going to a desk

  Background:
    Given I am not logged in

  Scenario: A tourist creates an account with a name, an email and a password
    When I register with the name "Ana Lopes", the email "ana@example.com" and the password "segura123" accepting the terms
    Then my account is created with the role USER
    And "ana@example.com" can log in with the password "segura123"

  Scenario: The email is stored in lower case
    When I register with the name "Ana Lopes", the email "Ana@Example.COM" and the password "segura123" accepting the terms
    Then my account is created with the role USER
    And "ana@example.com" can log in with the password "segura123"

  Scenario: A password shorter than 8 characters is refused
    When I register with the name "Ana Lopes", the email "ana@example.com" and the password "abc123" accepting the terms
    Then the request is refused with status 400 and the message "The password must have at least 8 characters"
    And no account exists for "ana@example.com"

  Scenario: An email that is already registered is refused with a clear message
    Given an account with the email "ana@example.com" exists
    When I register with the name "Ana Lopes", the email "ana@example.com" and the password "segura123" accepting the terms
    Then the request is refused with status 409 and the message "The email ana@example.com is already registered"

  Scenario: The same email in other letter cases is also refused
    Given an account with the email "ana@example.com" exists
    When I register with the name "Ana Lopes", the email "ANA@example.com" and the password "segura123" accepting the terms
    Then the request is refused with status 409 and the message "The email ana@example.com is already registered"

  Scenario: Registration without accepting the terms creates no account
    When I register with the name "Ana Lopes", the email "ana@example.com" and the password "segura123" without accepting the terms
    Then the request is refused with status 400 and the message "The terms of service and of use of the equipment must be accepted"
    And no account exists for "ana@example.com"

  Scenario: An email that is not an email is refused
    When I register with the name "Ana Lopes", the email "not-an-email" and the password "segura123" accepting the terms
    Then the request is refused with status 400 and the message "A valid email is required"

  Scenario: A self-registered account can only reach the user area
    Given I register with the name "Ana Lopes", the email "ana@example.com" and the password "segura123" accepting the terms
    And I am logged in with the email "ana@example.com" and the password "segura123"
    When I open the user area
    Then the access is allowed
    When I open the client manager area
    Then the access is refused with status 403
