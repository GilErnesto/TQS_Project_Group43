@SCRUM-164
Feature: Start and end a trip at a hub
  As a tourist
  I want to start and end my trip at a hub
  So that I only pay for the time I actually used the vehicle

  Background:
    Given I am logged in as a user
    And I have a payment method
    And a hub "Ribeira" at 41.14, -8.61
    And a hub "Foz" at 41.15, -8.67
    And an available e-bike with 80% battery at "Ribeira"
    And I have booked the e-bike at "Ribeira"

  Scenario: A trip from one hub to another is charged for the time used
    When I start my trip at "Ribeira"
    Then the e-bike from "Ribeira" is in use
    When I end my trip at "Foz" after 30 minutes
    Then I owe 4.50 € for 30 minutes, 0 of them overtime
    And the e-bike from "Ribeira" is available at "Foz"

  Scenario: A trip starts only at the hub where the vehicle is
    When I start my trip at "Foz"
    Then the trip is refused because the vehicle is at "Ribeira"

  @BR2
  Scenario: Time beyond the maximum duration and the grace period is charged as overtime
    Given I have started my trip at "Ribeira"
    When I end my trip at "Foz" after 135 minutes
    Then I owe 21.50 € for 135 minutes, 5 of them overtime

  Scenario: A trip cannot end at a hub without free space
    Given I have started my trip at "Ribeira"
    And "Foz" has no free space
    When I end my trip at "Foz" after 20 minutes
    Then the trip is refused with the message "The hub has no free space. End the trip at another hub."

  Scenario: I am told before my trip reaches its maximum duration
    Given I have started my trip at "Ribeira"
    When my trip has lasted 112 minutes
    Then I am told that my trip is about to reach its maximum duration

  @BR8
  Scenario: Until my trip is paid I cannot book another vehicle
    Given I have started my trip at "Ribeira"
    And I ended my trip at "Foz" after 10 minutes
    And an available e-scooter with 90% battery at "Ribeira"
    When I book the e-scooter at "Ribeira"
    Then the booking is refused with the message "You have a charge to pay. Pay it before booking or starting a trip."
