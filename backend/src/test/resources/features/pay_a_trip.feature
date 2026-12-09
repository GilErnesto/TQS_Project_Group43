@SCRUM-152
Feature: Pay a trip after it ended
  As a user
  I want to see what I owe and pay it when I choose
  So that I can book vehicles again

  Background:
    Given I am logged in as a user
    And I have registered the card "4242424242424242"
    And a hub "Ribeira" at 41.14, -8.61
    And a hub "Foz" at 41.15, -8.67
    And an available e-bike with 80% battery at "Ribeira"
    And I have booked the e-bike at "Ribeira"
    And I have started my trip at "Ribeira"
    And I ended my trip at "Foz" after 10 minutes

  Scenario: The trip I did not pay yet is listed with its amount
    Then I have 1 charge to pay, of 1.50 €

  @BR8
  Scenario: Paying the trip lets me book again
    Given an available e-scooter with 90% battery at "Ribeira"
    When I pay what I owe
    Then I have no charge to pay
    When I book the e-scooter at "Ribeira"
    Then my booking is confirmed and held for 20 minutes

  Scenario: Paying without a payment method asks me to add one
    Given I remove my payment method
    When I pay what I owe
    Then the payment is refused with the message "Add a payment method before paying."
    And I have 1 charge to pay, of 1.50 €
