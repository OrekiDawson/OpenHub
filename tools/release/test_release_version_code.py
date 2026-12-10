from pathlib import Path
import subprocess
import tempfile
import unittest


class ReleaseVersionCodeTest(unittest.TestCase):
    def test_validator_uses_only_public_release_tags_for_the_android_upgrade_floor(self):
        validator = Path(__file__).with_name("VerifyVersionCode.java").resolve()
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
            for tag, values in (
                ("v3.18.1", "VERSION_CODE = 313\nVERSION_CODE: 320\n"),
                ("v3.18.2", "VERSION_CODE = 313\n"),
                ("v3.18.3-rc.1", "VERSION_CODE 315\n"),
                ("v99.0.0", "VERSION_CODE = 900\n"),
            ):
                properties.write_text(values, encoding="utf-8")
                run_git("add", "gradle.properties")
                run_git("commit", "-qm", "准备发行夹具")
                run_git("tag", tag)
            public_tags = "v3.18.2\nv3.18.3-rc.1\n"

            for code, tags, expected, message in (
                ("00316", public_tags, 0, ""),
                ("315", public_tags, 1, "v3.18.3-rc.1 的 315"),
                ("314", public_tags, 1, "v3.18.3-rc.1 的 315"),
                ("316", public_tags + "v3.18.1\n", 1, "v3.18.1 的 320"),
                ("321", public_tags + "v3.18.1\n", 0, ""),
                ("315", "v3.18.2\n", 0, ""),
                ("313", "\n", 0, ""),
                ("0", "\n", 1, "VERSION_CODE"),
                ("2147483648", "\n", 1, "VERSION_CODE"),
                ("316", "v3.17.0\n", 1, "无法读取 已公开发行 v3.17.0"),
            ):
                with self.subTest(code=code, tags=tags):
                    properties.write_text(f"VERSION_CODE = {code}\n", encoding="utf-8")
                    result = subprocess.run(
                        ["java", "--source", "17", str(validator)],
                        input=tags, cwd=root, capture_output=True, encoding="utf-8",
                    )
                    self.assertEqual(expected, result.returncode, result.stdout + result.stderr)
                    self.assertIn(message, result.stdout + result.stderr)


if __name__ == "__main__":
    unittest.main()
