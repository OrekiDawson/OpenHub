import unittest
from collections import Counter
from pathlib import Path
from tempfile import TemporaryDirectory

from build_community_zh_resources import placeholder_bindings, placeholders_match, resource_matches


class ResourceComparisonTest(unittest.TestCase):
    def test_checks_resources_with_windows_and_generated_crlf(self):
        with TemporaryDirectory() as directory:
            path = Path(directory) / "strings.xml"
            self.assertFalse(resource_matches(path, b"one\ntwo\n"))
            path.write_bytes(b"one\r\ntwo\r\n")
            self.assertTrue(resource_matches(path, b"one\ntwo\n"))
            self.assertTrue(resource_matches(path, b"one\r\ntwo\r\n"))
            self.assertFalse(resource_matches(path, b"one\nchanged\n"))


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
        self.assertEqual(Counter({(1, "s", "", None): 1}), placeholder_bindings("%% then %s"))


    def test_rejects_integer_precision_even_with_same_binding(self):
        self.assertEqual(Counter({(1, "d", "", None): 1}), placeholder_bindings("%1$d"))
        with self.assertRaisesRegex(ValueError, r"\.2d"):
            placeholder_bindings("%1$.2d")

    def test_rejects_modifiers_java_formatter_does_not_accept(self):
        for invalid in ("%#d", "%+s", "%-s", "%0d", "%-08d", "%0$d", "%i"):
            with self.subTest(invalid=invalid), self.assertRaises(ValueError):
                placeholder_bindings(invalid)

    def test_preserves_valid_precision_and_literal_percent(self):
        self.assertEqual(
            placeholder_bindings("%1$.3s %% %2$+08.2f"),
            placeholder_bindings("%2$+08.2f：%1$.3s %%"),
        )

    def test_does_not_treat_percent_before_an_english_word_as_a_placeholder(self):
        self.assertEqual(placeholder_bindings("100% safe"), placeholder_bindings("100% 安全"))
        self.assertEqual(Counter({(1, "d", "", None): 1}), placeholder_bindings("% d"))
        with self.assertRaises(ValueError):
            placeholder_bindings("%1$ s")

    def test_rejects_changes_to_legal_width_or_precision(self):
        self.assertNotEqual(placeholder_bindings("%1$.2f"), placeholder_bindings("%1$.0f"))
        self.assertNotEqual(placeholder_bindings("%1$04d"), placeholder_bindings("%1$08d"))

    def test_rejects_bare_percent_and_unknown_conversions_in_formatted_translation(self):
        for text in ("进度：%1$d%", "进度：%1$d %q", "% 进度：%1$d"):
            with self.subTest(text=text), self.assertRaisesRegex(ValueError, "百分号"):
                placeholders_match("Progress: %1$d%%", text)

    def test_preserves_escaped_percent_and_plain_percentage(self):
        self.assertTrue(placeholders_match("Progress: %1$d%%%n", "进度：%1$d%%%n"))
        self.assertTrue(placeholders_match("100% safe", "100% 安全"))

    def test_preserves_literal_percent_units_in_formatted_resources(self):
        start = "Progress: %1$d%%"
        for text in ("进度：%1$d%%", "进度：%1$d%2%", "进度：%1$d%-3%", "进度：%1$d％"):
            with self.subTest(text=text):
                self.assertTrue(placeholders_match(start, text))
        self.assertFalse(placeholders_match(start, "进度：%1$d"))
        self.assertFalse(placeholders_match(start, "进度：%1$d%%%%"))
        with self.assertRaises(ValueError):
            placeholders_match(start, "进度：%1$d%0%")

    def test_keeps_numeric_space_flags_before_units(self):
        self.assertTrue(placeholders_match("Elapsed: % ds", "用时：%1$ d 秒"))
        self.assertFalse(placeholders_match("Elapsed: % ds", "用时未知"))
        self.assertTrue(placeholders_match("% fs", "%1$ f 秒"))
        self.assertTrue(placeholders_match("100% free", "100% 免费"))

    def test_precision_does_not_hide_missing_argument(self):
        self.assertNotEqual(placeholder_bindings("Price %.2f"), placeholder_bindings("价格未提供"))

    def test_zero_padding_keeps_explicit_argument_position(self):
        self.assertEqual(Counter({(2, "d", "4", None): 1}), placeholder_bindings("Issue %2$04d"))

    def test_position_and_type_are_preserved_with_formatting_flags(self):
        self.assertEqual(
            placeholder_bindings("%+7.2f from %-12s"),
            placeholder_bindings("%2$-12s：%1$+7.2f"),
        )
        self.assertNotEqual(placeholder_bindings("%+7.2f"), placeholder_bindings("%+7d"))

if __name__ == "__main__":
    unittest.main()
