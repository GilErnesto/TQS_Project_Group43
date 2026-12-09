@SCRUM-166
Feature: Recurring bookings
  As a resident who commutes daily
  I want to set up a recurring booking for the days and time I travel
  So that I do not have to book a vehicle by hand every evening

  Background:
    Given I am logged in as a user
    And I have a payment method
    And a hub "Ribeira" at 41.14, -8.61

  @BR17
  Scenario: Each booking is made within the day before it starts, with the fullest vehicle
    Given an available e-bike with 60% battery at "Ribeira"
    And an available e-scooter with 95% battery at "Ribeira"
    And I have a recurring booking every day at "Ribeira" starting in 2 hours
    When the recurring bookings are checked
    Then the e-scooter at "Ribeira" is booked for me at the time I asked for
    And I am told that a recurring booking was made

  @BR17
  Scenario: Without an available vehicle no booking is made and I am told
    Given I have a recurring booking every day at "Ribeira" starting in 2 hours
    When the recurring bookings are checked
    Then I have no booking
    And I am told that a recurring booking could not be made

  Scenario: A paused recurring booking makes no bookings
    Given an available e-bike with 80% battery at "Ribeira"
    And I have a recurring booking every day at "Ribeira" starting in 2 hours
    And I pause my recurring booking
    When the recurring bookings are checked
    Then I have no booking

  Scenario: Bookings are only made on my behalf with my consent
    When I set up a recurring booking at "Ribeira" without confirming my consent
    Then the recurring booking is not accepted, with the message "Confirm that bookings will be made on your behalf."
