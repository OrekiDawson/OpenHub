#!/usr/bin/env python3
"""等待当前 HEAD 的 Kody 审查，并阻断有效高优先级或未解决意见。"""

import json
import os
import sys
import time
import urllib.error
import urllib.request

API = "https://api.github.com"
KODY_APP_ID = 413034
TIMEOUT_SECONDS = 20 * 60


def request(url, token, payload=None):
    data = json.dumps(payload).encode() if payload is not None else None
    req = urllib.request.Request(
        url,
        data=data,
        headers={
            "Accept": "application/vnd.github+json",
            "Authorization": f"Bearer {token}",
            "X-GitHub-Api-Version": "2022-11-28",
            **({"Content-Type": "application/json"} if data else {}),
        },
    )
    with urllib.request.urlopen(req, timeout=30) as response:
        return json.load(response)


def fail(message):
    print(f"Kody 门禁失败：{message}", file=sys.stderr)
    raise SystemExit(1)


def main():
    token = os.environ["GITHUB_TOKEN"]
    repo = os.environ["GITHUB_REPOSITORY"]
    owner, name = repo.split("/", 1)
    event = json.load(open(os.environ["GITHUB_EVENT_PATH"], encoding="utf-8"))
    number = event["pull_request"]["number"]
    head = event["pull_request"]["head"]["sha"]

    deadline = time.monotonic() + TIMEOUT_SECONDS
    while True:
        result = request(f"{API}/repos/{repo}/commits/{head}/check-runs?per_page=100", token)
        checks = [
            item
            for item in result["check_runs"]
            if item.get("app", {}).get("id") == KODY_APP_ID
            and item.get("name") == "Kody Code Review"
        ]
        if checks:
            check = max(checks, key=lambda item: item.get("started_at") or "")
            if check.get("status") == "completed":
                if check.get("conclusion") != "success":
                    fail("当前 HEAD 的 Kody 审查未成功完成")
                break
        if time.monotonic() >= deadline:
            fail("等待当前 HEAD 的 Kody 审查超时或未找到对应检查")
        time.sleep(20)

    # 已解决线程仍可保留审查记录；高严重度结果只有在当前 HEAD 上出现时才阻断。
    comments = request(f"{API}/repos/{repo}/pulls/{number}/comments?per_page=100", token)
    high_findings = []
    for comment in comments:
        if comment.get("user", {}).get("login") != "kody-ai[bot]":
            continue
        if head not in (comment.get("commit_id"), comment.get("original_commit_id")):
            continue
        body = comment.get("body", "").lower()
        if "severity_level-critical" in body or "severity_level-high" in body:
            high_findings.append(comment.get("id"))
    if high_findings:
        fail(f"当前 HEAD 仍有 {len(high_findings)} 条 Critical/High 审查意见")

    query = """
    query($owner: String!, $name: String!, $number: Int!) {
      repository(owner: $owner, name: $name) {
        pullRequest(number: $number) {
          reviewThreads(first: 100) {
            nodes {
              isResolved
              comments(first: 50) {
                nodes { author { login } }
                pageInfo { hasNextPage }
              }
            }
            pageInfo { hasNextPage }
          }
        }
      }
    }
    """
    graph = request(
        "https://api.github.com/graphql",
        token,
        {"query": query, "variables": {"owner": owner, "name": name, "number": number}},
    )
    try:
        threads = graph["data"]["repository"]["pullRequest"]["reviewThreads"]
    except (KeyError, TypeError):
        fail("无法读取 PR 审查线程")
    if threads["pageInfo"]["hasNextPage"]:
        fail("PR 审查线程超过首批查询范围，拒绝在未完整核验时放行")
    for thread in threads["nodes"]:
        comments_page = thread["comments"]
        if comments_page["pageInfo"]["hasNextPage"]:
            fail("单个审查线程评论超过核验范围")
        is_kody = any(
            node.get("author", {}).get("login") == "kody-ai[bot]"
            for node in comments_page["nodes"]
        )
        if is_kody and not thread["isResolved"]:
            fail("存在未解决的 Kody 审查线程")

    print("Kody 门禁通过：当前 HEAD 审查完成，无当前提交 Critical/High 意见，Kody 线程均已解决。")


if __name__ == "__main__":
    main()
