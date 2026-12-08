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


if __name__ == "__main__":
    unittest.main()
