#!/usr/bin/env python3
"""校验 SemVer 2.0.0 发行版本，并要求优先级高于所有现有发行标签。"""

from __future__ import annotations

import re
import subprocess
import sys
from dataclasses import dataclass


VERSION_PATTERN = re.compile(
    r"^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)"
    r"(?:-((?:0|[1-9][0-9]*|[0-9A-Za-z-]*[A-Za-z-][0-9A-Za-z-]*)"
    r"(?:\.(?:0|[1-9][0-9]*|[0-9A-Za-z-]*[A-Za-z-][0-9A-Za-z-]*))*))?"
    r"(?:\+([0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*))?$",
    re.ASCII,
)


@dataclass(frozen=True)
class SemanticVersion:
    major: int
    minor: int
    patch: int
    prerelease: tuple[str, ...]


def parse_version(value: str) -> SemanticVersion:
    match = VERSION_PATTERN.fullmatch(value)
    if match is None:
        raise ValueError(f"无效的 SemVer 2.0.0 版本号：{value}")
    major, minor, patch, prerelease, _build = match.groups()
    return SemanticVersion(
        int(major),
        int(minor),
        int(patch),
        tuple(prerelease.split(".")) if prerelease else (),
    )


def compare(left: SemanticVersion, right: SemanticVersion) -> int:
    left_core = (left.major, left.minor, left.patch)
    right_core = (right.major, right.minor, right.patch)
    if left_core != right_core:
        return 1 if left_core > right_core else -1
    if not left.prerelease and not right.prerelease:
        return 0
    if not left.prerelease:
        return 1
    if not right.prerelease:
        return -1
    for left_id, right_id in zip(left.prerelease, right.prerelease):
        if left_id == right_id:
            continue
        left_numeric = left_id.isascii() and left_id.isdigit()
        right_numeric = right_id.isascii() and right_id.isdigit()
        if left_numeric and right_numeric:
            return 1 if int(left_id) > int(right_id) else -1
        if left_numeric != right_numeric:
            return -1 if left_numeric else 1
        return 1 if left_id > right_id else -1
    if len(left.prerelease) == len(right.prerelease):
        return 0
    return 1 if len(left.prerelease) > len(right.prerelease) else -1


def main() -> int:
    if len(sys.argv) != 2:
        print("用法：validate_semver.py <VERSION_NAME>", file=sys.stderr)
        return 2
    try:
        version = parse_version(sys.argv[1])
    except ValueError as error:
        print(str(error), file=sys.stderr)
        return 1

    tags = subprocess.run(
        ["git", "tag", "--list", "v*"], check=True, capture_output=True, text=True
    ).stdout.splitlines()
    latest = None
    for tag in tags:
        try:
            published = parse_version(tag.removeprefix("v"))
        except ValueError:
            continue
        if latest is None or compare(published, latest[1]) > 0:
            latest = (tag, published)
    if latest is not None:
        order = compare(version, latest[1])
        if order < 0:
            print(f"发行版本低于最新已发行版本 {latest[0]}。", file=sys.stderr)
            return 1
        if order == 0:
            print(f"版本优先级已由 {latest[0]} 发布；不创建重复发行版。")
            return 2
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
