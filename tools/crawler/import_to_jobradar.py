# -*- coding: utf-8 -*-
"""
把采集到的真实岗位导入「岗位雷达」。

流程：登录 -> 读取已有岗位（按来源链接去重）-> 逐个调用 POST /api/jobs 创建并自动解析 JD
      -> 可选调用 POST /api/jobs/{id}/analyze 用当前默认简历跑一次规则匹配。

用法：
    set JOBRADAR_PASSWORD=...            (或运行时输入)
    python import_to_jobradar.py --username demo
    python import_to_jobradar.py --username demo --limit 10 --dry-run
    python import_to_jobradar.py --username demo --category 电子通信与硬件,电气自动化与机器人
"""
from __future__ import annotations

import argparse
import getpass
import json
import os
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")

DEFAULT_FILE = Path(__file__).resolve().parent / "data" / "ncss_engineering_jobs.json"


class ApiError(RuntimeError):
    pass


class Client:
    def __init__(self, base_url: str, token: str | None = None):
        self.base = base_url.rstrip("/")
        self.token = token

    def call(self, method: str, path: str, payload: dict | None = None, timeout: int = 30):
        data = json.dumps(payload, ensure_ascii=False).encode("utf-8") if payload is not None else None
        headers = {"Accept": "application/json", "Content-Type": "application/json; charset=utf-8"}
        if self.token:
            headers["Authorization"] = "Bearer " + self.token
        req = urllib.request.Request(self.base + path, data=data, method=method, headers=headers)
        try:
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                body = json.loads(resp.read().decode("utf-8"))
        except urllib.error.HTTPError as e:
            detail = ""
            try:
                detail = e.read().decode("utf-8", errors="ignore")[:120]
            except Exception:
                pass
            raise ApiError(f"HTTP {e.code} {method} {path} {detail}".strip()) from None
        except urllib.error.URLError as e:
            raise ApiError(f"无法连接后端 {self.base}：{e.reason}") from None
        if not isinstance(body, dict) or body.get("code") != 0:
            msg = body.get("message") if isinstance(body, dict) else str(body)[:100]
            raise ApiError(f"{msg}（{method} {path}）")
        return body.get("data")


def login(base_url: str, username: str, password: str) -> tuple[Client, dict]:
    anon = Client(base_url)
    data = anon.call("POST", "/api/auth/login", {"username": username, "password": password})
    token = (data or {}).get("token")
    if not token:
        raise ApiError("登录成功但未返回 token")
    return Client(base_url, token), (data or {}).get("user") or {}


def default_resume(client: Client) -> dict | None:
    rows = client.call("GET", "/api/resumes") or []
    for r in rows:
        if r.get("isDefault") in (1, True, "1"):
            return r
    return rows[0] if rows else None


def wait_analysis(client: Client, analysis_id: int, timeout: float = 30.0) -> dict:
    deadline = time.time() + timeout
    last = {}
    while time.time() < deadline:
        last = client.call("GET", f"/api/analyses/{analysis_id}") or {}
        if last.get("status") and last.get("status") != "PROCESSING":
            return last
        time.sleep(0.3)
    return last


def main() -> int:
    ap = argparse.ArgumentParser(description="导入真实岗位到岗位雷达")
    ap.add_argument("--file", type=Path, default=DEFAULT_FILE)
    ap.add_argument("--base-url", default="http://localhost:8080")
    ap.add_argument("--username", default="demo")
    ap.add_argument("--password", default=os.environ.get("JOBRADAR_PASSWORD", ""))
    ap.add_argument("--limit", type=int, default=0, help="最多导入多少条，0 表示全部")
    ap.add_argument("--category", default="", help="只导入指定方向（逗号分隔，名称包含即匹配）")
    ap.add_argument("--no-analyze", action="store_true", help="只创建岗位，不跑匹配分析")
    ap.add_argument("--refresh", action="store_true", help="已导入的岗位重新解析 JD 并重跑匹配（规则升级后刷新用）")
    ap.add_argument("--dry-run", action="store_true", help="只列出将要导入的岗位")
    args = ap.parse_args()

    if not args.file.exists():
        print(f"找不到数据文件：{args.file}，请先运行 ncss_crawler.py")
        return 2
    payload = json.loads(args.file.read_text(encoding="utf-8"))
    jobs = payload.get("jobs") or []
    cats = [c.strip() for c in args.category.split(",") if c.strip()]
    if cats:
        jobs = [j for j in jobs if any(c in (j.get("category") or "") for c in cats)]
    if args.limit and args.limit > 0:
        jobs = jobs[: args.limit]
    if not jobs:
        print("没有符合条件的岗位")
        return 1

    password = args.password
    if not password and not args.dry_run:
        password = getpass.getpass(f"请输入 {args.username} 的密码：")
    if args.dry_run:
        client, existing, url_to_job, resume = None, set(), {}, None
    else:
        try:
            client, user = login(args.base_url, args.username, password)
            existing_jobs = client.call("GET", "/api/jobs") or []
            existing = {j.get("sourceUrl") for j in existing_jobs if j.get("sourceUrl")}
            url_to_job = {j.get("sourceUrl"): j for j in existing_jobs if j.get("sourceUrl")}
            resume = default_resume(client)
            print(f"已登录 {user.get('username')}（{user.get('nickname') or '-'}），现有岗位 {len(existing_jobs)} 个，"
                  f"默认简历：{(resume or {}).get('title') or '无'}")
        except ApiError as e:
            print(f"连接后端失败：{e}")
            return 2

    total = len(jobs)
    imported = skipped = failed = 0
    failures: list[tuple[str, str]] = []
    for idx, rec in enumerate(jobs, 1):
        title = (rec.get("title") or "").strip()
        company = (rec.get("company") or "").strip()
        tag = f"[{idx}/{total}] {title} | {company} | {rec.get('city') or ''}"
        existed = url_to_job.get(rec.get("source_url") or "")
        if existed and not args.refresh:
            skipped += 1
            print(f"{tag} -> 已导入，跳过")
            continue
        if args.dry_run:
            print(f"{tag} -> {'待刷新' if existed else '待导入'}（JD {len(rec.get('jd_raw') or '')} 字）")
            imported += 1
            continue

        try:
            if existed:
                job_id = existed.get("id")
                data = client.call("POST", f"/api/jobs/{job_id}/parse")
                action = "刷新"
            else:
                data = client.call("POST", "/api/jobs", {
                    "company": company,
                    "jobTitle": title,
                    "city": (rec.get("city") or "").strip() or "不限",
                    "salaryMin": rec.get("salary_min"),
                    "salaryMax": rec.get("salary_max"),
                    "sourceUrl": rec.get("source_url") or "",
                    "jdRaw": rec.get("jd_raw") or "",
                })
                job_id = ((data or {}).get("job") or {}).get("id")
                action = "导入"
            req_count = len((data or {}).get("requirements") or [])
            note = f"{action} 岗位#{job_id}，解析出 {req_count} 条要求"
            if not args.no_analyze and resume:
                started = client.call("POST", f"/api/jobs/{job_id}/analyze", {"resumeId": resume.get("id")}) or {}
                aid = started.get("analysisId")
                if aid:
                    res = wait_analysis(client, aid)
                    score = res.get("totalScore")
                    note += f"，匹配 {res.get('status')}" + (f" {float(score):.1f} 分" if isinstance(score, (int, float)) else "")
            imported += 1
            print(f"{tag} -> {note}")
        except ApiError as e:
            # 解析不出要求的岗位（JD 过于简略）会失败，记录下来继续下一条
            failed += 1
            failures.append((f"{title} | {company}", str(e)))
            print(f"{tag} -> 失败：{e}")
        time.sleep(0.05)

    print(f"\n完成：成功 {imported} 条，跳过 {skipped} 条，失败 {failed} 条")
    if failures:
        print("失败明细：")
        for name, reason in failures[:20]:
            print(f"  - {name}：{reason}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
