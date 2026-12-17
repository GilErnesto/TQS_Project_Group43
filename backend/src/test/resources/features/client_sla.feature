@SCRUM-45
Feature: SLA dashboard for availability and maintenance tickets
  As a client manager
  I want to see if the service meets the agreed SLA
  So that I can act when a hub or the maintenance falls below it

  Background:
    Given a hub "Horta" at 38.5, -28.6
    And a hub "Sintra" of another client at 38.8, -9.4
    And an unavailable e-bike with 80% battery at "Horta"
    And I am logged in as a client manager of the client of "Horta"
    And the client of "Horta" has the SLA targets 95% availability and 90% tickets closed within the SLA

  Scenario: Availability is the share of the day with at least one available vehicle
    Given the e-bike at "Horta" was available until 2026-12-07 at 18:00
    When I open the SLA of the day containing 2026-12-07
    Then the availability of the hub "Horta" is 75.0%

  Scenario: The share of maintenance tickets closed within the SLA is shown
    Given 4 tickets of the e-bike at "Horta" were due on 2026-12-07, 3 of them closed before their deadline
    When I open the SLA of the day containing 2026-12-07
    Then 4 tickets were due and 75.0% of them were closed within the SLA

  Scenario: Values below the agreed SLA are highlighted
    Given the e-bike at "Horta" was available until 2026-12-07 at 18:00
    And 4 tickets of the e-bike at "Horta" were due on 2026-12-07, 3 of them closed before their deadline
    When I open the SLA of the day containing 2026-12-07
    Then the availability of the hub "Horta" is highlighted as below the SLA
    And the tickets closed within the SLA are highlighted as below the SLA

  Scenario: Values that meet the agreed SLA are not highlighted
    Given the e-bike at "Horta" was available until 2026-12-08 at 00:00
    And 4 tickets of the e-bike at "Horta" were due on 2026-12-07, 4 of them closed before their deadline
    When I open the SLA of the day containing 2026-12-07
    Then the availability of the hub "Horta" is 100.0%
    And the availability of the hub "Horta" is not highlighted
    And the tickets closed within the SLA are not highlighted

  Scenario: The SLA targets shown are the ones agreed with the own client
    Given the client of "Sintra" has the SLA targets 80% availability and 70% tickets closed within the SLA
    When I open the SLA of the day containing 2026-12-07
    Then the targets shown are 95% availability and 90% tickets closed within the SLA

  Scenario: The SLA cannot be asked for a month
    When I open the SLA of the month containing 2026-12-07
    Then the request is refused as invalid
