@SCRUM-169
Feature: See my organisation's revenue
  As a client manager
  I want to see the revenue from my organisation's trips and the commission kept by PenedoMove
  So that I know what the service earns and what the platform costs the council

  Background:
    Given a hub "Ribeira" at 41.14, -8.61
    And I am logged in as the manager of the client of "Ribeira"

  Scenario: The manager sees the total charged, the commission and the net amount of a month
    Given a trip from "Ribeira" of 10.00 € paid in 2026-11, with a commission of 1.00 €
    And a trip from "Ribeira" of 5.00 € paid in 2026-11, with a commission of 0.50 €
    And a trip from "Ribeira" of 99.00 € paid in 2026-10, with a commission of 9.90 €
    When I ask for the revenue of 2026-11
    Then the total charged is 15.00 €, the commission 1.50 € and the net amount 13.50 €

  Scenario: Unpaid trips are listed apart and pay no commission
    Given a trip from "Ribeira" of 10.00 € paid in 2026-11, with a commission of 1.00 €
    And a trip from "Ribeira" of 4.50 € not paid in 2026-11
    When I ask for the revenue of 2026-11
    Then the total charged is 10.00 €, the commission 1.00 € and the net amount 9.00 €
    And 1 trip of 4.50 € is listed as not paid

  Scenario: The manager sees only their own organisation
    Given a hub "Foz" of another client at 41.15, -8.67
    And a trip from "Foz" of 20.00 € paid in 2026-11, with a commission of 2.00 €
    And a trip from "Foz" of 7.00 € not paid in 2026-11
    When I ask for the revenue of 2026-11
    Then the total charged is 0.00 €, the commission 0.00 € and the net amount 0.00 €
    And 0 trips of 0.00 € are listed as not paid
