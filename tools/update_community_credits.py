#!/usr/bin/env python3
# Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
# Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
#
# This program is free software: you can redistribute it and/or modify
# it under the terms of the GNU Affero General Public License as published by
# the Free Software Foundation (version 3 only).
#
# This program is distributed in the hope that it will be useful,
# but WITHOUT ANY WARRANTY; without even the implied warranty of
# MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
# GNU Affero General Public License for more details.
#
# You should have received a copy of the GNU Affero General Public License
# along with this program. If not, see <https://www.gnu.org/licenses/>.

"""更新随应用发布的 GitHub 社区榜单，只输出公开用户名和件数。"""

import argparse
import json
import os
import re
import subprocess
import tempfile
from collections import Counter
from collections.abc import Iterable
from datetime import datetime, timezone
from pathlib import Path

REPO = "zly2006/zhihu-plus-plus"
OUTPUT = Path(__file__).resolve().parents[1] / (
    "shared-feature-settings/src/commonMain/composeResources/files/community-credits.json"
)
LOGIN = re.compile(r"[A-Za-z0-9]+(?:-[A-Za-z0-9]+)*")
# GitHub 的仓库 issues 列表也包含 PR；二者共用同一套编号。
PROJECTION = (
    '.[] | {number, isPullRequest: has("pull_request"), '
    'user: (.user | if . == null then null else {id, login, type} end)}'
)


def fetch_records() -> str:
    result = subprocess.run(
        [
            "gh", "api", "--hostname", "github.com", "--method", "GET", "--paginate",
            f"repos/{REPO}/issues?state=all&per_page=100", "--jq", PROJECTION,
        ],
        stdin=subprocess.DEVNULL,
        stdout=subprocess.PIPE,
        stderr=subprocess.DEVNULL,
        encoding="utf-8",
        env={**os.environ, "GH_DEBUG": "", "GH_PROMPT_DISABLED": "1"},
    )
    if result.returncode != 0:
        raise ValueError(f"GitHub 请求失败（gh 退出码 {result.returncode}），请检查网络、gh 授权和限额")
    return result.stdout


def build_snapshot(lines: Iterable[str]) -> dict:
    contributions: dict[int, tuple[bool, int]] = {}
    logins: dict[int, str] = {}
    for line_number, line in enumerate(lines, start=1):
        if not line.strip():
            continue
        try:
            record = json.loads(line)
        except json.JSONDecodeError:
            raise ValueError(f"第 {line_number} 行不是有效的 JSON") from None
        if not isinstance(record, dict) or "user" not in record:
            raise ValueError(f"第 {line_number} 行缺少贡献记录字段")
        number, is_pr, user = record.get("number"), record.get("isPullRequest"), record["user"]
        if type(number) is not int or number <= 0 or type(is_pr) is not bool:
            raise ValueError(f"第 {line_number} 行的编号或 PR 标记无效")
        if user is None:
            continue
        if not isinstance(user, dict) or not isinstance(user.get("type"), str):
            raise ValueError(f"第 {line_number} 行的作者类型无效")
        if user["type"] != "User":
            continue
        user_id, login = user.get("id"), user.get("login")
        if type(user_id) is not int or user_id <= 0 or not isinstance(login, str):
            raise ValueError(f"第 {line_number} 行的作者字段无效")
        if len(login) > 39 or not LOGIN.fullmatch(login) or login.lower() == "ghost":
            continue
        if contributions.setdefault(number, (is_pr, user_id)) != (is_pr, user_id):
            raise ValueError(f"第 {line_number} 行与重复编号的作者或类型冲突")
        old_login = logins.get(user_id)
        if old_login is None or (login.lower(), login) < (old_login.lower(), old_login):
            logins[user_id] = login

    if len({login.lower() for login in logins.values()}) != len(logins):
        raise ValueError("不同用户 ID 对应相同用户名，请重新获取数据")
    counts = {False: Counter(), True: Counter()}
    for is_pr, user_id in contributions.values():
        counts[is_pr][user_id] += 1

    def board(is_pr: bool) -> list[dict]:
        ordered = sorted(counts[is_pr].items(), key=lambda row: (-row[1], logins[row[0]].lower()))
        return [{"login": logins[user_id], "count": count} for user_id, count in ordered]

    return {
        "generatedAt": datetime.now(timezone.utc).date().isoformat(),
        "pullRequests": board(True),
        "issues": board(False),
    }


def write_snapshot(path: Path, snapshot: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    temporary_path = None
    try:
        with tempfile.NamedTemporaryFile(
            mode="w", encoding="utf-8", newline="\n", dir=path.parent, delete=False,
        ) as output:
            temporary_path = Path(output.name)
            json.dump(snapshot, output, indent=2)
            output.write("\n")
            output.flush()
            os.fsync(output.fileno())
        temporary_path.replace(path)
    finally:
        if temporary_path is not None:
            temporary_path.unlink(missing_ok=True)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--input", type=Path,
        help="离线投影 JSONL：每行包含 number、isPullRequest 和 user（id、login、type 或 null）",
    )
    parser.add_argument("--output", type=Path, default=OUTPUT, help="输出位置（默认写入应用资源）")
    args = parser.parse_args()
    try:
        if args.input is None:
            snapshot = build_snapshot(fetch_records().splitlines())
        else:
            with args.input.open(encoding="utf-8-sig") as records:
                snapshot = build_snapshot(records)
        write_snapshot(args.output, snapshot)
    except (OSError, ValueError) as error:
        parser.exit(1, f"未更新榜单：{error}\n")
    print(f"已更新 {args.output}")


if __name__ == "__main__":
    main()
