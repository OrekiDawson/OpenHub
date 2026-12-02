import unittest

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


if __name__ == "__main__":
    unittest.main()
