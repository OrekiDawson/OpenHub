import unittest
from collections import Counter

from build_community_zh_resources import placeholder_bindings


class PlaceholderBindingsTest(unittest.TestCase):
    def test_detects_invalid_implicit_argument_reindexing(self):
        self.assertNotEqual(placeholder_bindings("%s"), placeholder_bindings("%2$s"))

    def test_allows_explicit_reordering_without_changing_arguments(self):
        self.assertEqual(
            placeholder_bindings("%s changed %d files"),
            placeholder_bindings("%2$d files changed by %1$s"),
        )

    def test_detects_reusing_one_argument_instead_of_two(self):
        self.assertNotEqual(placeholder_bindings("%s and %s"), placeholder_bindings("%1$s and %1$s"))

    def test_escaped_percent_does_not_create_a_placeholder(self):
        self.assertEqual(Counter(), placeholder_bindings("%%s"))
        self.assertEqual(Counter({(1, "s"): 1}), placeholder_bindings("%% then %s"))


    def test_precision_does_not_hide_missing_argument(self):
        self.assertNotEqual(placeholder_bindings("Price %.2f"), placeholder_bindings("价格未提供"))

    def test_zero_padding_keeps_explicit_argument_position(self):
        self.assertEqual(Counter({(2, "d"): 1}), placeholder_bindings("Issue %2$04d"))

    def test_position_and_type_are_preserved_with_formatting_flags(self):
        self.assertEqual(
            placeholder_bindings("%+7.2f from %-12s"),
            placeholder_bindings("%2$-12s：%1$+7.2f"),
        )
        self.assertNotEqual(placeholder_bindings("%+7.2f"), placeholder_bindings("%+7d"))

if __name__ == "__main__":
    unittest.main()
