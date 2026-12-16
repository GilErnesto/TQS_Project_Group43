@SCRUM-168
Feature: Set my organisation's rules
  As a client manager
  I want to set the maximum duration, the fees and the prices of my vehicles
  So that the service follows my organisation's policy

  Background:
    Given a hub "Ribeira" at 41.14, -8.61
    And a hub "Foz" at 41.15, -8.67

  Scenario: The manager changes the rules and sees them at once
    Given I am logged in as the manager of the client of "Ribeira"
    When I set the rules to 90 minutes at most, 0.50 € per extra minute, a 3.00 € no-show fee and e-bikes for tourists at 0.20 € per minute
    Then my organisation's rules are 90 minutes at most, 0.50 € per extra minute and a 3.00 € no-show fee
    And only tourists may use e-bikes, at 0.20 € per minute

  Scenario: Rules that make no sense are refused
    Given I am logged in as the manager of the client of "Ribeira"
    When I set the rules to 0 minutes at most, 0.50 € per extra minute, a 3.00 € no-show fee and e-bikes for tourists at 0.20 € per minute
    Then the rules are refused with the message "The maximum duration must be between 1 and 1440 minutes."

  @BR16
  Scenario: A trip keeps the price it was booked with
    Given I am logged in as a user
    And I have a payment method
    And an available e-bike with 80% battery at "Ribeira"
    And I have booked the e-bike at "Ribeira"
    And the client of "Ribeira" has changed the price of e-bikes for tourists to 0.30 € per minute
    And I have started my trip at "Ribeira"
    When I end my trip at "Foz" after 30 minutes
    Then I owe 4.50 € for 30 minutes, 0 of them overtime

  Scenario: New bookings use the new price at once
    Given I am logged in as a user
    And I have a payment method
    And an available e-bike with 80% battery at "Ribeira"
    And the client of "Ribeira" has changed the price of e-bikes for tourists to 0.30 € per minute
    And I have booked the e-bike at "Ribeira"
    And I have started my trip at "Ribeira"
    When I end my trip at "Foz" after 30 minutes
    Then I owe 9.00 € for 30 minutes, 0 of them overtime
