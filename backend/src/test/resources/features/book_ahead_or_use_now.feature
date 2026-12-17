@SCRUM-165
Feature: Book a vehicle in advance or use one now
  As a resident who commutes daily
  I want to book a vehicle in advance for the start of my shift, or start an immediate use at the hub
  So that I can get to work without depending on bus timetables

  Background:
    Given I am logged in as a user
    And I have a payment method
    And a hub "Ribeira" at 41.14, -8.61
    And an available e-bike with 80% battery at "Ribeira"

  @BR6
  Scenario: A vehicle can be booked for later and is kept for me until then
    When I book the e-bike at "Ribeira" for 8 hours from now
    Then my booking starts in 8 hours and is held for 20 minutes after that
    And the e-bike at "Ribeira" is reserved

  @BR6
  Scenario: A vehicle cannot be booked more than 24 hours in advance
    When I book the e-bike at "Ribeira" for 25 hours from now
    Then the booking is not accepted, with the message "A vehicle can be booked at most 24 hours in advance."
    And the e-bike at "Ribeira" is still available

  @BR5
  Scenario: Cancelling at least 15 minutes before the start is free
    Given I have booked the e-bike at "Ribeira" for 1 hour from now
    When I cancel my booking
    Then my booking has been cancelled
    And I owe nothing
    And the e-bike at "Ribeira" is still available

  @BR5
  Scenario: Cancelling later than that is charged the no-show fee
    Given I have booked the e-bike at "Ribeira" for 10 minutes from now
    When I cancel my booking
    Then my booking has been cancelled
    And I owe a no-show fee of 4.00 €

  Scenario: An available vehicle can be used now without a booking
    When I start using the e-bike at "Ribeira" without a booking
    Then the e-bike from "Ribeira" is in use

  @BR6
  Scenario: A booking for later cannot start before its start time
    Given I have booked the e-bike at "Ribeira" for 2 hours from now
    When I start my trip at "Ribeira"
    Then the trip is refused with the message "Your booking has not started yet."

  @BR7
  Scenario: With a booking I cannot use another vehicle at the same time
    Given I have booked the e-bike at "Ribeira" for 2 hours from now
    And an available e-scooter with 90% battery at "Ribeira"
    When I start using the e-scooter at "Ribeira" without a booking
    Then the trip is refused because I booked the e-bike at "Ribeira"
