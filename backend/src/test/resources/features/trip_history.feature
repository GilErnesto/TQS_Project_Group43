@SCRUM-167
Feature: See my past trips and what I was charged
  As a tourist
  I want to see my past trips and what I was charged in a month
  So that I can keep track of what I spend

  Background:
    Given I am logged in as a user
    And a hub "Ribeira" at 41.14, -8.61
    And a hub "Foz" at 41.15, -8.67
    And an available e-bike with 80% battery at "Ribeira"

  Scenario: A month shows its trips and no-show fees with the total charged
    Given I rode the e-bike from "Ribeira" to "Foz" on 2026-12-02 at 09:00 for 30 minutes, paying 4.50 €
    And I rode the e-bike from "Ribeira" to "Foz" on 2026-12-10 at 18:00 for 21 minutes, paying 3.20 €
    And I was charged a no-show fee of 2.00 € at "Ribeira" on 2026-12-05
    And I rode the e-bike from "Ribeira" to "Foz" on 2026-11-28 at 09:00 for 10 minutes, paying 1.50 €
    When I look at my trips of 2026-12
    Then I see 2 trips, the newest first, costing 7.70 €
    And I see 1 no-show fee costing 2.00 €
    And I was charged 9.70 € in total

  Scenario: A month without trips is empty
    When I look at my trips of 2026-01
    Then I see 0 trips, the newest first, costing 0.00 €
    And I was charged 0.00 € in total

  Scenario: The month must be given as year and month
    When I look at my trips of december
    Then the history is refused with the message "The month must be in the form yyyy-MM, for example 2026-12."
