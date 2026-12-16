@SCRUM-151
Feature: Pay automatically after the trip
  As a tourist
  I want to be charged automatically when I end my trip
  So that I only pay for the time I actually used, without paying upfront

  Background:
    Given I am logged in as a user
    And a hub "Ribeira" at 41.14, -8.61
    And a hub "Foz" at 41.15, -8.67
    And an available e-bike with 80% battery at "Ribeira"

  @BR8
  Scenario: Booking a vehicle takes no payment
    Given I have registered the card "4242424242424242"
    When I book the e-bike at "Ribeira"
    Then my booking is confirmed and held for 20 minutes
    And nothing has been charged to my payment method

  @BR8
  Scenario: Ending a trip charges the final amount to my card and I can book again
    Given I have registered the card "4242424242424242"
    And I have booked the e-bike at "Ribeira"
    And I have started my trip at "Ribeira"
    When I end my trip at "Foz" after 30 minutes
    And the payment sandbox collects the pending charges
    Then my trip has been paid with my payment method: 4.50 €
    Given an available e-scooter with 90% battery at "Ribeira"
    When I book the e-scooter at "Ribeira"
    Then my booking is confirmed and held for 20 minutes

  @BR2
  Scenario: The receipt shows the duration, the tariff, the overtime and the final charge
    Given I have registered the card "4242424242424242"
    And I have booked the e-bike at "Ribeira"
    And I have started my trip at "Ribeira"
    When I end my trip at "Foz" after 135 minutes
    Then my receipt shows 135 minutes at 0.15 € per minute, 5 of them overtime at 0.40 € per minute, and 21.50 € to pay

  @BR4
  Scenario: A booking that expires without the trip starting is charged the no-show fee
    Given I have registered the card "4242424242424242"
    And I have booked the e-bike at "Ribeira"
    When 21 minutes pass without my trip starting
    And the payment sandbox collects the pending charges
    Then my no-show fee has been paid with my payment method: 4.00 €

  @BR8
  Scenario: A refused card leaves the charge to pay and blocks new bookings
    Given I have registered the card "4000000000000341"
    And I have booked the e-bike at "Ribeira"
    And I have started my trip at "Ribeira"
    When I end my trip at "Foz" after 30 minutes
    And the payment sandbox collects the pending charges
    Then the payment of my trip was refused and 4.50 € is still to pay
    Given an available e-scooter with 90% battery at "Ribeira"
    When I book the e-scooter at "Ribeira"
    Then the booking is refused with the message "You have a charge to pay. Pay it before booking or starting a trip."

  @BR8
  Scenario: A trip not paid within 30 minutes is recorded as unpaid and I stay blocked
    Given I have registered the card "4000000000000341"
    And I have booked the e-bike at "Ribeira"
    And I have started my trip at "Ribeira"
    And I ended my trip at "Foz" after 30 minutes
    And the payment sandbox collects the pending charges
    When the 30 minutes to pay have passed
    Then my trip is recorded as unpaid: 4.50 €
    Given an available e-scooter with 90% battery at "Ribeira"
    When I book the e-scooter at "Ribeira"
    Then the booking is refused with the message "You have a charge to pay. Pay it before booking or starting a trip."
