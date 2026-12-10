import os
from pathlib import Path
import subprocess
import tempfile
import textwrap
import unittest


class ReleaseNotesTest(unittest.TestCase):
    def test_first_release_uses_product_notes_and_later_release_uses_public_tag(self):
        repository = Path(__file__).resolve().parents[2]
        note_path = Path("docs/first-release.md")
        product_notes = (repository / note_path).read_text(encoding="utf-8")
        workflow = (repository / ".github/workflows/release.yml").read_text(encoding="utf-8")
        notes_step = workflow.split("      - name: 生成简体中文发行日志\n", 1)[1].split(
            "\n      - name: 发布 GitHub Release", 1
        )[0]
        script = textwrap.dedent(notes_step.split("        run: |\n", 1)[1])
        fake_api = 'gh() { printf "%s\\n" "$PUBLISHED_TAGS"; }\n'

        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)

            def git(*args):
                return subprocess.check_output(
                    ["git", "-c", "user.name=OpenHub Test", "-c", "user.email=test@example.invalid",
                     "-c", "commit.gpgsign=false", "-c", "tag.gpgsign=false",
                     "-c", "core.hooksPath=.git/fixture-hooks", *args],
                    cwd=root, encoding="utf-8", stderr=subprocess.PIPE,
                ).strip()

            git("init", "-q", "--template=")
            git("commit", "--allow-empty", "-qm", "上游版本")
            git("tag", "v3.18.2")
            git("commit", "--allow-empty", "-qm", "前次公开发行")
            git("tag", "v3.18.3-rc.1")
            git("commit", "--allow-empty", "-qm", "新增功能")
            git("commit", "--allow-empty", "-qm", "准备发行")
            release_commit = git("rev-parse", "HEAD")
            git("commit", "--allow-empty", "-qm", "提交之后的改动")
            git("tag", "v99.0.0")
            (root / "docs").mkdir()
            (root / note_path).write_text(product_notes, encoding="utf-8")

            for tags, expected in (
                ("", product_notes),
                ("v99.0.0", product_notes),
                ("v99.0.0\nv3.18.3-rc.1", "- 准备发行\n- 新增功能\n"),
            ):
                with self.subTest(tags=tags):
                    env = dict(os.environ, RELEASE_VERSION="3.18.3", RELEASE_COMMIT=release_commit,
                               RELEASE_NOTES_PATH="notes.md", GITHUB_SERVER_URL="https://github.com",
                               GITHUB_REPOSITORY="example/OpenHub", PUBLISHED_TAGS=tags)
                    subprocess.run(["bash", "-c", fake_api + script], cwd=root, env=env, check=True)
                    download_url = "https://github.com/example/OpenHub/releases/download/v3.18.3"
                    header = (
                        "## OpenHub 3.18.3\n\n"
                        f"**推荐下载：[OpenHub Universal APK]({download_url}/app-normal-release.apk)**"
                        f" · [SHA-256]({download_url}/app-normal-release.apk.sha256)\n\n"
                        "Universal APK 包含 arm64-v8a 和 x86_64，适用于 Android 12L（API 32）及以上。\n\n"
                    )
                    self.assertEqual(header + expected, (root / "notes.md").read_text(encoding="utf-8"))


if __name__ == "__main__":
    unittest.main()
