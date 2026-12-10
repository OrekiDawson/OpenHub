from pathlib import Path
import subprocess
import sys
import tempfile
import unittest


class ReleaseVersionCodeTest(unittest.TestCase):
    def test_validator_uses_only_public_release_tags_for_the_android_upgrade_floor(self):
        validator = Path(__file__).with_name("validate_semver.py").resolve()
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            properties = root / "gradle.properties"

            def run_git(*args):
                subprocess.run(
                    ["git", "-c", "user.name=OpenHub Test", "-c", "user.email=test@example.invalid",
                     "-c", "commit.gpgsign=false", "-c", "tag.gpgsign=false",
                     "-c", "core.hooksPath=.git/fixture-hooks", *args],
                    cwd=root, check=True, capture_output=True,
                )

            run_git("init", "-q", "--template=")
            for tag, code in (("v3.18.2", 313), ("v3.18.3-rc.1", 315), ("v99.0.0", 900)):
                properties.write_text(f"VERSION_CODE = {code}\n", encoding="utf-8")
                run_git("add", "gradle.properties")
                run_git("commit", "-qm", "准备发行夹具")
                run_git("tag", tag)
            public_tags = "v3.18.2\nv3.18.3-rc.1\n"

            for version, code, tags, expected, message in (
                ("3.18.3", "00316", public_tags, 0, ""),
                ("3.18.3", "315", public_tags, 1, "v3.18.3-rc.1 的 315"),
                ("3.18.3", "314", public_tags, 1, "v3.18.3-rc.1 的 315"),
                ("3.18.3", "315", "v3.18.2\n", 0, ""),
                ("3.18.3", "313", "\n", 0, ""),
                ("3.18.3", "0", "\n", 1, "VERSION_CODE"),
                ("3.18.3", "2147483648", "\n", 1, "VERSION_CODE"),
                ("3.18.3", "316", "v3.18.1\n", 1, "无法从已公开发行"),
                ("3.18.2", "313", "v3.18.2\n", 2, "不创建重复发行版"),
            ):
                with self.subTest(version=version, code=code, tags=tags):
                    properties.write_text(f"VERSION_CODE = {code}\n", encoding="utf-8")
                    result = subprocess.run(
                        [sys.executable, str(validator), version], input=tags, cwd=root,
                        capture_output=True, encoding="utf-8",
                    )
                    self.assertEqual(expected, result.returncode, result.stdout + result.stderr)
                    self.assertIn(message, result.stdout + result.stderr)


if __name__ == "__main__":
    unittest.main()
