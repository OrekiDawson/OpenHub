import unittest

from validate_semver import check_release_version, compare, parse_version


class SemanticVersionTest(unittest.TestCase):
    def test_rejects_non_ascii_digits_and_leading_zeroes(self):
        for version in ("3.18.3١", "03.18.3", "3.18.03-alpha.01"):
            with self.subTest(version=version), self.assertRaises(ValueError):
                parse_version(version)

    def test_build_metadata_does_not_increase_precedence(self):
        self.assertEqual(compare(parse_version("3.18.3+fix.1"), parse_version("3.18.3")), 0)

    def test_prerelease_order_matches_semver(self):
        self.assertLess(compare(parse_version("3.18.3-alpha.2"), parse_version("3.18.3-alpha.10")), 0)
        self.assertLess(compare(parse_version("3.18.3-rc.1"), parse_version("3.18.3")), 0)

    def test_only_published_release_tags_block_or_skip_a_release(self):
        self.assertEqual(check_release_version("3.18.3", []), (0, ""))
        self.assertEqual(check_release_version("3.18.3", ["v3.18.2"]), (0, ""))
        self.assertEqual(check_release_version("3.18.2+fix.1", ["v3.18.2"])[0], 2)
        self.assertEqual(check_release_version("3.18.1", ["v3.18.2"])[0], 1)

    def test_rejects_semver_upgrade_that_existing_clients_do_not_detect(self):
        status, message = check_release_version("3.18.3-rc-2", ["v3.18.3-rc-10"])
        self.assertEqual(status, 1)
        self.assertIn("已安装客户端无法识别", message)

if __name__ == "__main__":
    unittest.main()
