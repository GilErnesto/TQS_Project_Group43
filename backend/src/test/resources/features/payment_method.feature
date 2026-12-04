@SCRUM-150
Feature: Register a payment method
  As a tourist
  I want to register a payment method in the payment sandbox
  So that I can book vehicles and pay after each trip

  Background:
    Given I am logged in as a user

  Scenario: A card accepted by the sandbox becomes my payment method
    When I register the card "4242424242424242"
    Then my payment method is a card labelled "Visa •••• 4242"

  Scenario: Replacing my card with MB WAY
    Given I have registered the card "4242424242424242"
    When I register MB WAY with the number "912345000"
    Then my payment method is MB WAY labelled "MB WAY •••• 000"
    And I have only one active payment method
    And my previous payment method was removed from the payment sandbox

  Scenario: Removing my payment method
    Given I have registered the card "4242424242424242"
    When I remove my payment method
    Then I have no payment method

  Scenario: A card refused by the sandbox does not replace my current payment method
    Given I have registered MB WAY with the number "912345000"
    When I register the card "4000000000000002"
    Then the payment method is refused with the message "The card was declined by the payment sandbox."
    And my payment method is MB WAY labelled "MB WAY •••• 000"

  Scenario: The label never shows the full card number
    When I register the card "5555555555554444"
    Then my payment method is a card labelled "Mastercard •••• 4444"
    And my payment method does not show the number "5555555555554444"
