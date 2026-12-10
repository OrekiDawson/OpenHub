import os
from pathlib import Path
import re
import subprocess
import textwrap
import unittest


class SigningPreflightTest(unittest.TestCase):
    def test_preflight_reports_all_missing_names_and_keeps_values_private(self):
        workflow = (Path(__file__).resolve().parents[2] / ".github/workflows/release.yml").read_text(encoding="utf-8")
        step = workflow.split("      - name: 检查正式签名配置是否齐全\n", 1)[1].split(
            "\n      - name: 配置 JDK", 1
        )[0]
        script = textwrap.dedent(step.split("        run: |\n", 1)[1])
        names = (
            "RELEASE_KEYSTORE_BASE64", "RELEASE_STORE_PASSWORD", "RELEASE_KEY_ALIAS", "RELEASE_KEY_PASSWORD",
            "RELEASE_HYBRID_KEYSTORE_BASE64", "RELEASE_HYBRID_STORE_PASSWORD", "RELEASE_CLASSICAL_LINEAGE_BASE64",
            "RELEASE_PQC_LINEAGE_BASE64", "RELEASE_CLASSICAL_CERT_SHA256", "RELEASE_PQC_CERT_SHA256",
        )
        mappings = re.findall(r"^          (RELEASE_\w+): \$\{\{ secrets\.(RELEASE_\w+) }}$", step, re.MULTILINE)
        self.assertEqual([(name, name) for name in names], mappings)
        self.assertIn("if: steps.freshness.outputs.stale != 'true' && steps.release.outputs.publish == 'true'", step)

        fake_value = "fixture-secret-value"
        env = dict(os.environ, **dict.fromkeys(names, fake_value))
        env["RELEASE_KEY_ALIAS"] = "oreki"
        for missing, alias, status in (
            ((), "oreki", 0),
            (names[4:], "oreki", 1),
            (names, "", 1),
            ((names[0], names[-1]), "oreki", 1),
            ((), "fixture-wrong-alias", 1),
        ):
            with self.subTest(missing=missing, alias=alias):
                fixture = dict(env, RELEASE_KEY_ALIAS=alias)
                fixture.update(dict.fromkeys(missing, ""))
                if missing:
                    fixture.pop(missing[-1])
                result = subprocess.run(["bash", "-c", script], env=fixture, capture_output=True, encoding="utf-8")
                output = result.stdout + result.stderr
                self.assertEqual(status, result.returncode, output)
                self.assertNotIn(fake_value, output)
                self.assertNotIn("fixture-wrong-alias", output)
                self.assertEqual(set(missing), set(re.findall(r"\bRELEASE_[A-Z0-9_]+\b", output)))
                if status == 0:
                    self.assertEqual("", output)
                if alias == "fixture-wrong-alias":
                    self.assertIn("oreki", output)


if __name__ == "__main__":
    unittest.main()
