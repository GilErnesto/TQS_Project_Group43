@SCRUM-167
Feature: See my past trips by month
  As a tourist
  I want to see the trips I made in a month and what they cost
  So that I can check what I was charged

  Background:
    Given I am logged in as a user
    And a hub "Ribeira" at 41.14, -8.61
    And a hub "Foz" at 41.15, -8.67
    And an available e-bike with 80% battery at "Ribeira"

  Scenario: The month lists my trips, newest first, with the totals
    Given I rode the e-bike from "Ribeira" to "Foz" on "2026-11-03T08:00:00Z" for 20 minutes and paid 3.00 €
    And I rode the e-bike from "Foz" to "Ribeira" on "2026-11-25T18:00:00Z" for 30 minutes and paid 4.80 €
    When I look at my trips of "2026-11"
    Then I see 2 trips costing 7.80 € in total
    And the first trip went from "Foz" to "Ribeira" in 30 minutes for 4.80 €

  Scenario: Trips of another month are left out
    Given I rode the e-bike from "Ribeira" to "Foz" on "2026-10-31T10:00:00Z" for 20 minutes and paid 3.00 €
    When I look at my trips of "2026-11"
    Then I see 0 trips costing 0.00 € in total

  Scenario: A month that cannot be read is refused
    When I look at my trips of "novembro"
    Then my trips are refused as a bad request
