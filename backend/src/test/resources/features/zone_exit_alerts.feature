@SCRUM-175
Feature: Alert when a vehicle in use leaves its restricted zone
  As a platform admin
  I want to be alerted when a vehicle in use leaves its restricted zone
  So that I can contact the user and recover the vehicle if needed

  Background:
    Given I log in with the role "admin"
    And a hub "Horta" at 41.5, -7.6
    And the client of "Horta" has a zone "Zona Norte" from -7.78, 41.4 to -7.5, 41.6
    And an in-use e-bike with 80% battery at "Horta"
    And "ana@example.com" is riding the e-bike at "Horta"

  Scenario: A reading outside the zone raises an alert with the vehicle, the user, the position and the time
    When the e-bike at "Horta" reports the position 41.7, -7.6
    Then an open zone exit alert shows the e-bike at "Horta", the user "ana@example.com" and the position 41.7, -7.6
    And the alert of the e-bike at "Horta" was raised less than 10 seconds after the reading

  Scenario: A reading inside the zone raises no alert
    When the e-bike at "Horta" reports the position 41.5, -7.55
    Then no zone exit alert exists for the e-bike at "Horta"

  Scenario: The user is warned in the app
    When the e-bike at "Horta" reports the position 41.7, -7.6
    Then "ana@example.com" is warned in the app about the e-bike at "Horta"

  Scenario: Readings that keep outside the zone keep a single alert
    When the e-bike at "Horta" reports the position 41.7, -7.6
    And the e-bike at "Horta" reports the position 41.71, -7.6
    Then there is 1 open zone exit alert for the e-bike at "Horta"

  Scenario: The alert closes when the vehicle returns to the zone
    Given the e-bike at "Horta" reports the position 41.7, -7.6
    When the e-bike at "Horta" reports the position 41.5, -7.6
    Then the zone exit alert of the e-bike at "Horta" is closed with the reason RETURNED

  Scenario: An admin closes an open alert
    Given the e-bike at "Horta" reports the position 41.7, -7.6
    When I close the zone exit alert of the e-bike at "Horta"
    Then the zone exit alert of the e-bike at "Horta" is closed with the reason ADMIN

  Scenario: After an admin closes the alert no new one is raised until the vehicle returns
    Given the e-bike at "Horta" reports the position 41.7, -7.6
    And I close the zone exit alert of the e-bike at "Horta"
    When the e-bike at "Horta" reports the position 41.72, -7.6
    Then there are 0 open zone exit alerts for the e-bike at "Horta"
    When the e-bike at "Horta" reports the position 41.5, -7.6
    And the e-bike at "Horta" reports the position 41.7, -7.6
    Then there is 1 open zone exit alert for the e-bike at "Horta"

  Scenario: A vehicle that is not on a trip is not checked
    Given an available e-scooter with 80% battery at "Horta"
    When the e-scooter at "Horta" reports the position 41.7, -7.6
    Then no zone exit alert exists for the e-scooter at "Horta"

  Scenario: An admin creates a zone for a client
    When I create the zone "Zona Sul" for the client of "Horta" covering -7.9, 41.0 to -7.7, 41.2
    Then the zones of the client of "Horta" include "Zona Sul"

  Scenario: A zone whose area is not a polygon is refused
    When I create a zone "Zona Torta" for the client of "Horta" with an area that is not a polygon
    Then the request is refused with status 400 and the message "The area must be a valid GeoJSON Polygon or MultiPolygon"

  Scenario: A removed zone no longer shows
    When I remove the zone "Zona Norte" of the client of "Horta"
    Then the zones of the client of "Horta" do not include "Zona Norte"

  Scenario: A client manager cannot see the alerts
    Given I log in with the role "client manager"
    When I open the open zone exit alerts
    Then the access is refused with status 403
