@SCRUM-163
Feature: Book a vehicle
  As a tourist
  I want to book an available vehicle at a hub
  So that I know it will be there when I arrive

  Background:
    Given I am logged in as a user
    And a hub "Ribeira" at 41.14, -8.61

  Scenario: An available vehicle is held for me for 20 minutes
    Given I have a payment method
    And an available e-bike with 80% battery at "Ribeira"
    When I book the e-bike at "Ribeira"
    Then my booking is confirmed and held for 20 minutes
    And the e-bike at "Ribeira" is reserved

  Scenario: Without a payment method the booking is not confirmed
    Given an available e-bike with 80% battery at "Ribeira"
    When I book the e-bike at "Ribeira"
    Then the booking is refused with the message "Add a payment method before booking a vehicle."
    And the e-bike at "Ribeira" is still available

  Scenario: A vehicle with a battery below the minimum cannot be booked
    Given I have a payment method
    And an available e-scooter with 15% battery at "Ribeira"
    When I book the e-scooter at "Ribeira"
    Then the booking is refused with the message "The vehicle's battery is too low to book it."

  Scenario: A vehicle someone else has just booked cannot be booked
    Given I have a payment method
    And an available e-bike with 80% battery at "Ribeira"
    And someone else has booked the e-bike at "Ribeira"
    When I book the e-bike at "Ribeira"
    Then the booking is refused with the message "The vehicle is not available. Someone else may have just booked it."

  @BR4
  Scenario: A booking not used within 20 minutes expires and the no-show fee is charged
    Given I have a payment method
    And an available e-bike with 80% battery at "Ribeira"
    And I have booked the e-bike at "Ribeira"
    When 21 minutes pass without my trip starting
    Then my booking has expired
    And the e-bike at "Ribeira" is still available
    And I owe a no-show fee of 4.00 €

  @BR4
  Scenario: A vehicle whose hold has ended can be booked by someone else at once
    Given I have a payment method
    And an available e-bike with 80% battery at "Ribeira"
    And I have booked the e-bike at "Ribeira"
    And the hold of my booking ended 1 minute ago
    When someone else has booked the e-bike at "Ribeira"
    Then my booking has expired
    And I owe a no-show fee of 4.00 €

  Scenario: A booking is cancelled without a fee when the vehicle needs repair
    Given I have a payment method
    And an available e-bike with 80% battery at "Ribeira"
    And I have booked the e-bike at "Ribeira"
    When the e-bike at "Ribeira" reports the fault "BRAKE"
    Then my booking has been cancelled
    And I am told that my booking was cancelled
    And I owe nothing
