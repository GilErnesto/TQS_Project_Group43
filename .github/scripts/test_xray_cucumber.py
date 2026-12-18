import pathlib
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).parent))

import xray_cucumber


class ResultTagTest(unittest.TestCase):

    def setUp(self):
        self.tags= {
            "The KPIs of a day are exported as <format>": "@TEST_SCRUM-1",
            "The export of a <period> shows the same values as the dashboard": "@TEST_SCRUM-2",
            "A vehicle that is <state> cannot be moved": "@TEST_SCRUM-3",
            "An export format that does not exist is refused": "@TEST_SCRUM-4",
        }

    def test_plain_scenario_name_is_found_as_before(self):
        self.assertEqual("@TEST_SCRUM-4", xray_cucumber.result_tag("An export format that does not exist is refused", self.tags))

    def test_outline_row_with_the_placeholder_filled_in_finds_its_test(self):
        self.assertEqual("@TEST_SCRUM-1", xray_cucumber.result_tag("The KPIs of a day are exported as CSV", self.tags))
        self.assertEqual("@TEST_SCRUM-1", xray_cucumber.result_tag("The KPIs of a day are exported as PDF", self.tags))

    def test_placeholder_in_the_middle_of_the_name_is_matched(self):
        self.assertEqual("@TEST_SCRUM-2", xray_cucumber.result_tag("The export of a week shows the same values as the dashboard", self.tags))

    def test_placeholder_value_with_a_hyphen_is_matched(self):
        self.assertEqual("@TEST_SCRUM-3", xray_cucumber.result_tag("A vehicle that is in-use cannot be moved", self.tags))

    def test_surrounding_spaces_are_ignored(self):
        self.assertEqual("@TEST_SCRUM-1", xray_cucumber.result_tag("  The KPIs of a day are exported as CSV ", self.tags))

    def test_unknown_scenario_has_no_test(self):
        self.assertIsNone(xray_cucumber.result_tag("Something nobody wrote", self.tags))


if __name__ == "__main__":
    unittest.main()
