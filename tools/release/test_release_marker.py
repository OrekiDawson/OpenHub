import os
from pathlib import Path
import subprocess
import tempfile
import textwrap
import unittest


class ReleaseMarkerTest(unittest.TestCase):
    def test_marker_controls_release_and_survives_later_commits(self):
        workflow = (Path(__file__).resolve().parents[2] / ".github/workflows/release.yml").read_text(encoding="utf-8")
        start = workflow.index('          version="$(sed -n')
        end = workflow.index("          published_tags=", start)
        script = textwrap.dedent(workflow[start:end]) + '\necho eligible >> "$GITHUB_OUTPUT"\n'

        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            output = root / "output"
            env = dict(os.environ, GITHUB_OUTPUT=str(output), GITHUB_STEP_SUMMARY=str(root / "summary"))
            for version, marker, expected in (
                ("3.18.2", "", False),
                ("3.18.2", "3.18.1", False),
                ("3.18.3-rc.1", "3.18.3-rc.1", True),
                ("3.18.3", "3.18.3", True),
                ("3.18.4", "3.18.3", False),
                ("3.18.4", "3.18.4", True),
            ):
                with self.subTest(version=version, marker=marker):
                    (root / "gradle.properties").write_text(
                        f"VERSION_NAME = {version}\nRELEASE_VERSION = {marker}\n",
                        encoding="utf-8",
                    )
                    output.write_text("", encoding="utf-8")
                    subprocess.run(["bash", "-c", script], cwd=root, env=env, check=True)
                    self.assertEqual(expected, "eligible" in output.read_text(encoding="utf-8"))

    def test_publish_marks_only_semver_prereleases(self):
        step = (Path(__file__).resolve().parents[2] / ".github/workflows/release.yml").read_text(encoding="utf-8")
        script = textwrap.dedent(step.split("      - name: 发布 GitHub Release\n", 1)[1].split("        run: |\n", 1)[1])
        fake_commands = r"""
git() { printf '%s\trefs/heads/main\n' "$FIXTURE_MAIN_SHA"; }
gh() { printf '%s\n' "$@" > published-args; }
"""
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            release = root / "release"
            release.mkdir()
            (release / "app-normal-release.apk").touch()
            (release / "app-fullName-release.apk").touch()
            env = dict(os.environ, RELEASE_DIR="release", RELEASE_COMMIT="test-commit",
                       RELEASE_NOTES_PATH="发行说明.md")
            args_file = root / "published-args"
            for version, is_prerelease, main_sha in (
                ("3.18.3", False, "test-commit"),
                ("3.18.3+build-7", False, "test-commit"),
                ("3.18.3-rc.1", True, "test-commit"),
                ("3.18.3-rc.1+build-7", True, "test-commit"),
                ("3.18.3-rc.1", True, "new-main"),
            ):
                with self.subTest(version=version, main=main_sha):
                    args_file.unlink(missing_ok=True)
                    subprocess.run(["bash", "-c", fake_commands + script], cwd=root,
                                   env=dict(env, RELEASE_VERSION=version, FIXTURE_MAIN_SHA=main_sha),
                                   check=True, capture_output=True)
                    if main_sha != env["RELEASE_COMMIT"]:
                        self.assertFalse(args_file.exists())
                        continue
                    args = args_file.read_text(encoding="utf-8").splitlines()
                    self.assertEqual(["release", "create", f"v{version}"], args[:3])
                    self.assertEqual(is_prerelease, "--prerelease" in args)
                    self.assertEqual(is_prerelease, "--latest=false" in args)
                    self.assertEqual(env["RELEASE_COMMIT"], args[args.index("--target") + 1])
                    self.assertEqual(env["RELEASE_NOTES_PATH"], args[args.index("--notes-file") + 1])


if __name__ == "__main__":
    unittest.main()
