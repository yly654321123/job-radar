#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""岗位雷达业务逻辑深度回归测试。

覆盖：真实 24365 JD 匹配证据链、投递状态机完整生命周期、面试准备题、
PDF 上传边界、Unicode 输入、岗位检索过滤。

运行前启动后端 http://localhost:8080；使用临时账号，不影响演示数据。
用法：python tools/api_business_test.py
"""
import json
import os
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid

BASE = "http://localhost:8080"
SNAPSHOT = os.path.join(os.path.dirname(__file__), "crawler", "data", "ncss_engineering_jobs.json")
TOKEN = None
CHECKS = []
FAILURES = []


def call(method, path, body=None, form=None, expect=(0,)):
    global TOKEN
    url = BASE + path
    headers = {}
    if TOKEN:
        headers["Authorization"] = "Bearer " + TOKEN
    data = None
    if form is not None:
        boundary = "----JobRadarBiz" + uuid.uuid4().hex
        parts = []
        for k, v in form.items():
            if isinstance(v, tuple):
                filename, content, ctype = v
                if isinstance(content, str):
                    content = content.encode("utf-8")
                parts.append(
                    f"--{boundary}\r\nContent-Disposition: form-data; name=\"{k}\"; filename=\"{filename}\"\r\n"
                    f"Content-Type: {ctype}\r\n\r\n".encode("utf-8") + content + b"\r\n"
                )
            else:
                parts.append(f"--{boundary}\r\nContent-Disposition: form-data; name=\"{k}\"\r\n\r\n{v}\r\n".encode("utf-8"))
        parts.append(f"--{boundary}--\r\n".encode("utf-8"))
        data = b"".join(parts)
        headers["Content-Type"] = "multipart/form-data; boundary=" + boundary
    elif body is not None:
        data = json.dumps(body, ensure_ascii=False).encode("utf-8")
        headers["Content-Type"] = "application/json; charset=utf-8"
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    status, text = 0, ""
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            status, text = resp.status, resp.read().decode("utf-8", "replace")
    except urllib.error.HTTPError as e:
        status, text = e.code, e.read().decode("utf-8", "replace")
    except Exception as e:
        FAILURES.append(f"{method} {path}: 请求异常 {e}")
        return None
    try:
        payload = json.loads(text)
    except ValueError:
        payload = None
    code = payload.get("code") if isinstance(payload, dict) else None
    allowed = set(expect if isinstance(expect, (tuple, list, set)) else (expect,))
    if status >= 500 or "Unhandled exception" in text or code not in allowed:
        FAILURES.append(f"{method} {path}: HTTP {status}, code {code}, 期望 {allowed}, 响应 {text[:220]}")
    return payload


def check(condition, label, detail=""):
    CHECKS.append((label, bool(condition), detail))
    if not condition:
        FAILURES.append(f"[断言失败] {label}: {detail}")


def wait_analysis(analysis_id, timeout=15):
    deadline = time.time() + timeout
    while time.time() < deadline:
        r = call("GET", f"/api/analyses/{analysis_id}")
        if r and r.get("data") and r["data"].get("status") != "PROCESSING":
            return r["data"]
        time.sleep(0.3)
    return None


def main():
    global TOKEN
    username = "biz_" + uuid.uuid4().hex[:10]
    call("POST", "/api/auth/register", {"username": username, "password": "Biz@123456", "nickname": "业务测试"})
    login = call("POST", "/api/auth/login", {"username": username, "password": "Biz@123456"})
    TOKEN = login["data"]["token"]

    resume = call("POST", "/api/resumes/text", {
        "title": "业务测试简历",
        "rawText": (
            "姓名：李工，计算机科学与技术本科，2027届。\n"
            "熟悉 Java 基础语法、面向对象编程、数据结构与算法、MySQL 关系型数据库。\n"
            "项目：基于 Spring Boot 与 MyBatis 的招聘信息匹配系统，使用 JUnit 编写单元测试，Git 进行版本管理。\n"
            "了解 Python 脚本开发与 Linux 常用命令，掌握 HTML、CSS、Vue 3 前端基础。"
        )
    })
    rid = resume["data"]["id"]

    # 1. 真实 24365 JD 匹配证据链
    with open(SNAPSHOT, encoding="utf-8") as f:
        jobs = json.load(f)["jobs"]
    samples = [j for j in jobs if j.get("jd_raw") and len(j["jd_raw"]) >= 80][:5]
    check(len(samples) == 5, "真实岗位快照可用", f"候选 {len(samples)} 条")
    for idx, sample in enumerate(samples, 1):
        created = call("POST", "/api/jobs", {
            "company": sample["company"][:120],
            "jobTitle": sample["title"][:120],
            "city": sample["city"][:60],
            "salaryMin": sample.get("salary_min"),
            "salaryMax": sample.get("salary_max"),
            "sourceUrl": sample.get("source_url", ""),
            "jdRaw": sample["jd_raw"],
        })
        jid = created["data"]["job"]["id"]
        reqs = created["data"]["requirements"]
        check(len(reqs) > 0, f"真实JD#{idx}解析出要求", f"job={jid}, 要求数={len(reqs)}")
        started = call("POST", f"/api/jobs/{jid}/analyze", {"resumeId": rid})
        aid = started["data"]["analysisId"]
        analysis = wait_analysis(aid)
        check(analysis is not None and analysis["status"] == "SUCCESS", f"真实JD#{idx}分析完成", f"analysis={aid}")
        if not analysis:
            continue
        score = float(analysis.get("totalScore") or 0)
        check(0 <= score <= 100, f"真实JD#{idx}分数在0-100", str(score))
        check(analysis.get("engine") == "RULE", f"真实JD#{idx}规则引擎降级", str(analysis.get("engine")))
        check(analysis.get("promptVersion") == "v3", f"真实JD#{idx}使用v3提示版本", str(analysis.get("promptVersion")))
        items = analysis.get("items") or []
        check(len(items) > 0, f"真实JD#{idx}生成匹配明细", f"明细数={len(items)}")
        for it in items:
            level = it.get("matchLevel")
            verified = it.get("evidenceVerified")
            quote = it.get("evidenceQuote") or ""
            advice = it.get("gapAdvice") or ""
            check(level in ("MATCH", "PARTIAL", "GAP"), f"真实JD#{idx}匹配级别合法", str(level))
            if level in ("MATCH", "PARTIAL"):
                check(verified == 1 and len(quote) >= 4, f"真实JD#{idx}命中项有已验证证据", f"{level}/{verified}/{quote[:40]}")
                if level == "MATCH":
                    check(advice == "", f"真实JD#{idx}MATCH项无缺口建议", advice[:40])
                else:
                    check(advice != "", f"真实JD#{idx}PARTIAL项有改进建议", advice[:40])
            else:
                check(verified == 0 and quote == "" and advice != "", f"真实JD#{idx}缺口项无证据但有建议", f"{verified}/{quote}/{advice[:40]}")
        cached = call("POST", f"/api/jobs/{jid}/analyze", {"resumeId": rid})
        check(cached["data"].get("cached") is True, f"真实JD#{idx}命中分析缓存", str(cached["data"]))

    # 2. 投递状态机完整生命周期 + 事件日志
    lifecycle = call("POST", "/api/jobs", {
        "company": "状态机测试公司", "jobTitle": "Java工程师", "city": "上海",
        "jdRaw": "岗位要求：本科及以上学历，熟悉 Java、Spring Boot、MySQL，具备 JUnit 单元测试经验。"
    })
    app_id = lifecycle["data"]["application"]["id"]
    transitions = [
        ("APPLIED", None), ("WRITTEN_TEST", None), ("INTERVIEW", None), ("OFFER", None),
        ("REJECTED", "薪资未达成一致"), ("TO_APPLY", None), ("WITHDRAWN", "已找到其他工作"),
    ]
    for stage, reason in transitions:
        payload = {"stage": stage}
        if reason:
            payload["closedReason"] = reason
        r = call("PATCH", f"/api/applications/{app_id}/stage", payload)
        check(r["data"]["application"]["stage"] == stage, f"状态机流转到 {stage}", str(r["data"]["application"]["stage"]))
        if reason:
            check(r["data"]["application"]["closedReason"] == reason, f"状态机 {stage} 保存结束原因", str(r["data"]["application"]["closedReason"]))
    detail = call("GET", f"/api/applications/{app_id}")
    check(len(detail["data"]["events"]) == len(transitions) + 1,
          "状态机事件日志完整", f"期望 {len(transitions) + 1}，实际 {len(detail['data']['events'])}")

    # 3. 面试准备题与掌握程度（需先完成一次匹配分析）
    started = call("POST", f"/api/jobs/{app_id}/analyze", {"resumeId": rid})
    check(wait_analysis(started["data"]["analysisId"]) is not None, "生命周期岗位完成匹配分析")
    qs = call("POST", f"/api/jobs/{app_id}/questions/generate")
    q_list = qs["data"] or []
    check(len(q_list) > 0, "生成面试准备题", f"题数={len(q_list)}")
    if q_list:
        qid = q_list[0]["id"]
        call("PATCH", f"/api/questions/{qid}", {"masteryStatus": "WEAK"})
        call("PATCH", f"/api/questions/{qid}", {"masteryStatus": "NO_SUCH_STATUS"}, expect=400)
        call("DELETE", f"/api/questions/{qid}")

    # 4. PDF 上传边界
    call("POST", "/api/resumes/upload", form={"file": ("empty.pdf", b"", "application/pdf")}, expect=400)
    call("POST", "/api/resumes/upload", form={"file": ("broken.pdf", b"%PDF-1.4\ngarbage", "application/pdf")}, expect=400)
    call("POST", "/api/resumes/upload", form={"file": ("huge.pdf", b"x" * (11 * 1024 * 1024), "application/pdf")}, expect=400)

    # 5. Unicode / Emoji 与检索过滤
    uni = call("POST", "/api/jobs", {
        "company": "星河科技🚀", "jobTitle": "嵌入式开发（IOT）", "city": "深圳",
        "jdRaw": "岗位要求：本科及以上学历，熟悉 C 语言、嵌入式 Linux 驱动开发，有 STM32 项目经验优先。"
    })
    uid = uni["data"]["job"]["id"]
    check(uni["data"]["job"]["company"] == "星河科技🚀", "公司名称保留 Emoji 字符", str(uni["data"]["job"]["company"]))
    search = call("GET", "/api/jobs?q=" + urllib.parse.quote("星河科技🚀"))
    check(any(j["id"] == uid for j in (search["data"] or [])), "按 Emoji 关键词检索命中", str(search["data"]))
    by_stage = call("GET", "/api/jobs?stage=WITHDRAWN")
    check(any(j["id"] == lifecycle["data"]["job"]["id"] for j in (by_stage["data"] or [])), "按投递阶段筛选岗位", str(by_stage["data"]))

    passed = sum(1 for c in CHECKS if c[1])
    print(f"\n业务断言: {len(CHECKS)}  通过: {passed}  失败: {len(CHECKS) - passed}")
    if FAILURES:
        print("\n失败明细:")
        for f in FAILURES:
            print("  " + f)
        return 1
    print("全部通过：匹配证据链、状态机、题目、上传边界与检索均正常。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
