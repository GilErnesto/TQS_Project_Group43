@SCRUM-147
Feature: See the zones where I may ride on the map
  As a tourist
  I want to see the restricted zones on the map
  So that I stay inside the area where the vehicle may be used

  Background:
    Given I am logged in as a user
    And a hub "Aldeia" at 41.50, -7.60
    And a hub "Litoral" of another client at 40.64, -8.65

  Scenario: The zones of a client are drawn with their area
    Given the client of "Aldeia" has a zone "Vale" from -7.70, 41.45 to -7.55, 41.55
    When I look at the zones of the client of "Aldeia"
    Then I see the zone "Vale" with a polygon from -7.70, 41.45 to -7.55, 41.55

  Scenario: Another client's zones are not drawn for this client
    Given the client of "Aldeia" has a zone "Vale" from -7.70, 41.45 to -7.55, 41.55
    And the client of "Litoral" has a zone "Ria" from -8.70, 40.60 to -8.60, 40.70
    When I look at the zones of the client of "Aldeia"
    Then I see only the zone "Vale"

  Scenario: A removed zone is no longer drawn
    Given the client of "Aldeia" has a zone "Vale" from -7.70, 41.45 to -7.55, 41.55
    And the client of "Aldeia" has a zone "Antiga" from -7.80, 41.40 to -7.75, 41.45
    And the zone "Antiga" was removed
    When I look at the zones of the client of "Aldeia"
    Then I see only the zone "Vale"
