@SCRUM-153
Feature: Calculate the commission automatically
  As a client manager
  I want the commission for PenedoMove to be calculated automatically on each paid trip
  So that the revenue split is correct without manual work

  Background:
    Given I am logged in as a user
    And a hub "Ribeira" at 41.14, -8.61
    And a hub "Foz" at 41.15, -8.67
    And the client of "Ribeira" pays a commission of 10%
    And an available e-bike with 80% battery at "Ribeira"

  Scenario: A paid trip is split between PenedoMove and the client
    Given I have registered the card "4242424242424242"
    And I have booked the e-bike at "Ribeira"
    And I have started my trip at "Ribeira"
    And I ended my trip at "Foz" after 30 minutes
    When the payment sandbox collects the pending charges
    Then my trip has been paid with my payment method: 4.50 €
    And PenedoMove keeps 0.45 € and the client of "Ribeira" gets 4.05 €

  Scenario: A paid no-show fee is split too
    Given I have registered the card "4242424242424242"
    And I have booked the e-bike at "Ribeira"
    When 21 minutes pass without my trip starting
    And the payment sandbox collects the pending charges
    Then PenedoMove keeps 0.40 € and the client of "Ribeira" gets 3.60 €

  Scenario: A payment that fails pays no commission
    Given I have registered the card "4000000000000341"
    And I have booked the e-bike at "Ribeira"
    And I have started my trip at "Ribeira"
    And I ended my trip at "Foz" after 30 minutes
    When the payment sandbox collects the pending charges
    Then the payment of my trip was refused and 4.50 € is still to pay
    And no commission has been recorded

  Scenario: Refunding a trip reverses its commission
    Given I have registered the card "4242424242424242"
    And I have booked the e-bike at "Ribeira"
    And I have started my trip at "Ribeira"
    And I ended my trip at "Foz" after 30 minutes
    And the payment sandbox collects the pending charges
    When an administrator refunds my trip
    Then the commission of my trip has been reversed
