@SCRUM-161
Feature: Roles limit what each account can do
  As a platform admin
  I want each account to have a role that limits what it can do
  So that users, client managers, technicians and admins only reach the features they need

  Scenario Outline: An account reaches only the area of its role
    Given I log in with the role "<role>"
    When I open the <area> area
    Then the access is <result>

    Examples:
      | role           | area           | result                  |
      | user           | user           | allowed                 |
      | user           | client manager | refused with status 403 |
      | user           | technician     | refused with status 403 |
      | user           | admin          | refused with status 403 |
      | client manager | client manager | allowed                 |
      | client manager | user           | refused with status 403 |
      | client manager | admin          | refused with status 403 |
      | technician     | technician     | allowed                 |
      | technician     | admin          | refused with status 403 |
      | admin          | admin          | allowed                 |
      | admin          | client manager | refused with status 403 |

  Scenario Outline: A request without a session is refused with status 401
    Given I am not logged in
    When I open the <area> area
    Then the access is refused with status 401

    Examples:
      | area           |
      | user           |
      | client manager |
      | technician     |
      | admin          |

  Scenario: A session expires after 30 days of inactivity
    Then sessions expire after 30 days of inactivity

  Scenario: An admin changes the role of an account and the change is logged
    Given I log in with the role "admin"
    And an account "tiago@example.com" with the role USER exists
    When I change the role of "tiago@example.com" to TECHNICIAN
    Then the account "tiago@example.com" has the role TECHNICIAN
    And the change of "tiago@example.com" from USER to TECHNICIAN is logged with my name as author and the time of the change

  Scenario: A client manager needs a client
    Given I log in with the role "admin"
    And an account "tiago@example.com" with the role USER exists
    When I change the role of "tiago@example.com" to CLIENT_MANAGER
    Then the request is refused with status 400 and the message "A client manager must be linked to a client"
    And the account "tiago@example.com" has the role USER

  Scenario: A client manager cannot change the role of an account
    Given I log in with the role "client manager"
    And an account "tiago@example.com" with the role USER exists
    When I change the role of "tiago@example.com" to TECHNICIAN
    Then the access is refused with status 403
    And the account "tiago@example.com" has the role USER

  Scenario: An admin cannot change their own role
    Given I log in with the role "admin"
    When I change my own role to USER
    Then the request is refused with status 409 and the message "An admin cannot change their own role"
    And my role is still ADMIN
