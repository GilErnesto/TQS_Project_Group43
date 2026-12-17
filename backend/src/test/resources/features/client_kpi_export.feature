@SCRUM-46
Feature: Export the KPIs of a period
  As a client manager
  I want to export the KPIs of a selected period
  So that I can present them at council meetings

  Background:
    Given a hub "Horta" at 38.5, -28.6
    And an available e-bike with 80% battery at "Horta"
    And an available e-scooter with 80% battery at "Horta"
    And I am logged in as a client manager of the client of "Horta"
    And the e-bike at "Horta" rode 30 minutes on 2026-12-07 at 10:00
    And the e-bike at "Horta" rode 30 minutes on 2026-12-07 at 12:00
    And the e-bike at "Horta" rode 30 minutes on 2026-12-07 at 14:00
    And the e-scooter at "Horta" rode 20 minutes on 2026-12-07 at 11:00

  Scenario Outline: The KPIs of a day are exported as <format>
    When I export the KPIs of the day containing 2026-12-07 as <format>
    Then the file is a <format> file named "<name>"
    And the file shows the same KPIs as the dashboard of that period

    Examples:
      | format | name                                     |
      | CSV    | penedomove-kpis-2026-12-07-2026-12-07.csv |
      | PDF    | penedomove-kpis-2026-12-07-2026-12-07.pdf |

  Scenario Outline: The export of a <period> shows the same values as the dashboard
    When I export the KPIs of the <period> containing 2026-12-07 as CSV
    Then the file shows the same KPIs as the dashboard of that period

    Examples:
      | period |
      | week   |
      | month  |

  Scenario: An export format that does not exist is refused
    When I export the KPIs of the day containing 2026-12-07 as XLSX
    Then the request is refused as invalid
