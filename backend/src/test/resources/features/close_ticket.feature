@SCRUM-180
Feature: Close a maintenance ticket after the repair
  As a field technician
  I want to close a ticket after the repair
  So that the vehicle can be used again

  Background:
    Given a hub "Horta" at 38.5, -28.6
    And I am logged in as a technician

  Scenario: The technician records what was repaired and the cause of the damage
    Given a maintenance e-bike with 80% battery at "Horta"
    And the e-bike at "Horta" has an open minor ticket due in 10 hours
    And I took the ticket of the e-bike at "Horta"
    When I close the ticket of the e-bike at "Horta" with the repair "Replaced the brake pads" and the cause "Worn out by use"
    Then the ticket of the e-bike at "Horta" is closed with the repair "Replaced the brake pads" and the cause "Worn out by use"

  @BR14
  Scenario Outline: The vehicle becomes available again unless its battery is below the minimum
    Given a maintenance e-bike with <battery>% battery at "Horta"
    And the e-bike at "Horta" has an open blocking ticket due in 10 hours
    And I took the ticket of the e-bike at "Horta"
    When I close the ticket of the e-bike at "Horta" with the repair "Replaced the brake pads" and the cause "Worn out by use"
    Then the state of the e-bike at "Horta" is <state>

    Examples:
      | battery | state       |
      | 20      | available   |
      | 80      | available   |
      | 19      | unavailable |

  Scenario: A ticket closed before its deadline records that it was within the SLA
    Given a maintenance e-bike with 80% battery at "Horta"
    And the e-bike at "Horta" has an open blocking ticket due in 3 hours
    And I took the ticket of the e-bike at "Horta"
    When I close the ticket of the e-bike at "Horta" with the repair "Replaced the brake pads" and the cause "Worn out by use"
    Then the ticket of the e-bike at "Horta" records that it was closed within the SLA deadline

  Scenario: A ticket closed after its deadline records that it was not within the SLA
    Given a maintenance e-bike with 80% battery at "Horta"
    And the e-bike at "Horta" has an open blocking ticket that was due 1 hour ago
    And I took the ticket of the e-bike at "Horta"
    When I close the ticket of the e-bike at "Horta" with the repair "Replaced the brake pads" and the cause "Worn out by use"
    Then the ticket of the e-bike at "Horta" records that it was closed after the SLA deadline

  Scenario: A ticket nobody took cannot be closed
    Given a maintenance e-bike with 80% battery at "Horta"
    And the e-bike at "Horta" has an open minor ticket due in 10 hours
    When I close the ticket of the e-bike at "Horta" with the repair "Replaced the brake pads" and the cause "Worn out by use"
    Then closing the ticket is refused as a conflict with "The ticket must be taken before it is closed."
    And the ticket of the e-bike at "Horta" is not closed
    And the state of the e-bike at "Horta" is maintenance

  Scenario: A ticket that another technician is working on cannot be closed
    Given a maintenance e-bike with 80% battery at "Horta"
    And the e-bike at "Horta" has an open minor ticket due in 10 hours
    And the ticket of the e-bike at "Horta" is assigned to a technician named "Ana"
    When I close the ticket of the e-bike at "Horta" with the repair "Replaced the brake pads" and the cause "Worn out by use"
    Then closing the ticket is refused as a conflict with "The ticket is assigned to another technician."
    And the ticket of the e-bike at "Horta" is not closed
    And the state of the e-bike at "Horta" is maintenance

  Scenario: The repair and the cause are both required
    Given a maintenance e-bike with 80% battery at "Horta"
    And the e-bike at "Horta" has an open minor ticket due in 10 hours
    And I took the ticket of the e-bike at "Horta"
    When I close the ticket of the e-bike at "Horta" with the repair "" and the cause "Worn out by use"
    Then closing the ticket is refused as invalid with "What was repaired is required."
    When I close the ticket of the e-bike at "Horta" with the repair "Replaced the brake pads" and the cause ""
    Then closing the ticket is refused as invalid with "The cause of the damage is required."
    And the ticket of the e-bike at "Horta" is not closed
    And the state of the e-bike at "Horta" is maintenance
