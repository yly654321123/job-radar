#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""岗位雷达探索性回归：越权隔离 / 状态机矩阵 / 极端分页 / 特殊字符 / 面试边界 / 真实岗位分析。

与既有四套脚本互补，本脚本专注此前未覆盖的交叉场景，目标是把隐蔽缺陷逼出来。
运行前启动后端 http://localhost:8080；使用临时账号，不触碰演示账号数据。
用法：python tools/api_explore_test.py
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
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TOKEN = None
CHECKS = []
FAILURES = []


def call(method, path, body=None, expect=(0,)):
    global TOKEN
    headers = {}
    if TOKEN:
        headers["Authorization"] = "Bearer " + TOKEN
    data = None
    if body is not None:
        data = json.dumps(body, ensure_ascii=False).encode("utf-8")
        headers["Content-Type"] = "application/json; charset=utf-8"
    req = urllib.request.Request(BASE + path, data=data, headers=headers, method=method)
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


def as_list(d):
    if isinstance(d, list):
        return d
    if isinstance(d, dict):
        return d.get("items") or d.get("records") or d.get("list") or []
    return []


def wait_analysis(analysis_id, timeout=20):
    deadline = time.time() + timeout
    while time.time() < deadline:
        r = call("GET", f"/api/analyses/{analysis_id}")
        if r and r.get("data") and r["data"].get("status") != "PROCESSING":
            return r["data"]
        time.sleep(0.2)
    return None


def new_user(tag, nickname):
    username = tag + "_" + uuid.uuid4().hex[:10]
    call("POST", "/api/auth/register", {"username": username, "password": "Exp@123456", "nickname": nickname})
    return call("POST", "/api/auth/login", {"username": username, "password": "Exp@123456"})["data"]["token"]


def main():
    global TOKEN
    TOKEN = new_user("explore_a", "探索测试A")

    resume = call("POST", "/api/resumes/text", {
        "title": "探索测试简历",
        "rawText": "姓名：李工，计算机科学与技术本科。\n"
                   "项目：使用 Java、Spring Boot、MySQL 与 Redis 开发订单匹配系统，使用 JUnit 做单元测试，"
                   "熟悉 Git、Docker、Python 与 Linux。\n"
                   "实习：在某科技公司参与后端接口开发与性能优化。"
    })
    rid = resume["data"]["id"]
    jd = ("岗位要求：\n1. 本科及以上学历，计算机相关专业；\n"
          "2. 熟悉 Java 与 Spring Boot 开发；\n3. 熟悉 MySQL 数据库设计；\n"
          "4. 有 JUnit 单元测试经验；\n5. 了解 Redis 缓存与 Docker 部署。")
    created = call("POST", "/api/jobs", {
        "company": "探索科技", "jobTitle": "Java后端开发", "city": "上海", "jdRaw": jd
    })
    jid = created["data"]["job"]["id"]
    app_id = created["data"]["application"]["id"]
    started = call("POST", f"/api/jobs/{jid}/analyze", {"resumeId": rid})
    ana_id = started["data"]["analysisId"]
    ana = wait_analysis(ana_id)
    check(ana is not None and ana["status"] == "SUCCESS", "前置分析成功", str(ana_id))

    qgen = call("POST", f"/api/jobs/{jid}/questions/generate")
    qlist = call("GET", f"/api/jobs/{jid}/questions")["data"]
    check(len(qlist) > 0, "前置题目生成成功", str(len(qlist)))
    qid = qlist[0]["id"]

    itv = call("POST", f"/api/applications/{app_id}/interviews", {
        "interviewTime": "2099-06-01T14:00:00", "roundNo": 1, "format": "视频面试", "notes": "一面"
    })
    itv_id = itv["data"]["interviews"][0]["id"]

    # ---------- 1. 跨用户越权隔离 ----------
    token_a = TOKEN
    TOKEN = new_user("explore_b", "探索测试B")
    forbidden = [
        ("GET", f"/api/resumes/{rid}", None),
        ("POST", f"/api/resumes/{rid}/versions", {"title": "越权版本"}),
        ("PATCH", f"/api/resumes/{rid}/default", None),
        ("DELETE", f"/api/resumes/{rid}", None),
        ("GET", f"/api/jobs/{jid}", None),
        ("PUT", f"/api/jobs/{jid}", {"jobTitle": "越权修改"}),
        ("DELETE", f"/api/jobs/{jid}", None),
        ("PUT", f"/api/jobs/{jid}/requirements", {"requirements": []}),
        ("POST", f"/api/jobs/{jid}/analyze", {"resumeId": rid}),
        ("POST", f"/api/jobs/{jid}/questions/generate", None),
        ("GET", f"/api/applications/{app_id}", None),
        ("PATCH", f"/api/applications/{app_id}/stage", {"stage": "APPLIED"}),
        ("PATCH", f"/api/applications/{app_id}", {"nextActionNote": "越权"}),
        ("POST", f"/api/applications/{app_id}/interviews", {"interviewTime": "2099-06-01T14:00:00"}),
        ("GET", f"/api/analyses/{ana_id}", None),
        ("PUT", f"/api/interviews/{itv_id}", {"interviewTime": "2099-06-02T14:00:00"}),
        ("DELETE", f"/api/interviews/{itv_id}", None),
        ("PATCH", f"/api/questions/{qid}", {"masteryStatus": "WEAK"}),
        ("DELETE", f"/api/questions/{qid}", None),
    ]
    for method, path, body in forbidden:
        r = call(method, path, body, expect=(404, 400))
        check(r is not None, f"越权被拒绝 {method} {path}", str(r))

    b_resumes = call("GET", "/api/resumes")["data"]
    b_jobs = call("GET", "/api/jobs?size=100")["data"]
    b_apps = call("GET", "/api/applications")["data"]
    b_itvs = call("GET", "/api/interviews")["data"]
    check(all(x.get("id") != rid for x in as_list(b_resumes)), "B 简历列表不含 A 的简历")
    check(all(x.get("id") != jid for x in as_list(b_jobs)), "B 岗位列表不含 A 的岗位")
    check(all(x.get("id") != app_id for x in as_list(b_apps)), "B 看板不含 A 的投递")
    check(all(x.get("id") != itv_id for x in as_list(b_itvs)), "B 面试列表不含 A 的面试")
    TOKEN = token_a

    # ---------- 2. 状态机全矩阵（7x7，每个起点独立记录） ----------
    stages = ["TO_APPLY", "APPLIED", "WRITTEN_TEST", "INTERVIEW", "OFFER", "REJECTED", "WITHDRAWN"]
    matrix_jd = ("岗位要求：\n1. 本科及以上学历；\n2. 熟悉 Java 与 MySQL；\n3. 具备良好的沟通能力。")
    matrix_mismatch = 0
    matrix_illegal = 0
    for src in stages:
        for dst in stages:
            created_m = call("POST", "/api/jobs", {
                "company": "矩阵公司", "jobTitle": "测试工程师", "city": "南京", "jdRaw": matrix_jd
            })
            mid = created_m["data"]["application"]["id"]
            if src != "TO_APPLY":
                call("PATCH", f"/api/applications/{mid}/stage", {"stage": src})
            before = call("GET", f"/api/applications/{mid}")["data"]
            r = call("PATCH", f"/api/applications/{mid}/stage", {"stage": dst}, expect=(0, 400))
            after = call("GET", f"/api/applications/{mid}")["data"]
            allowed = r is not None and r.get("code") == 0
            si, di = stages.index(src), stages.index(dst)
            if si < 5 and di < 5:
                expect_ok = di > si
            elif si < 5:
                expect_ok = True
            elif di == 0:
                expect_ok = True
            else:
                expect_ok = False
            if dst == src:
                expect_ok = True  # 同态为空操作，不写事件
            if allowed != expect_ok:
                matrix_mismatch += 1
                check(False, f"流转规则 {src}->{dst}", f"实际允许={allowed}, 期望={expect_ok}")
            if not allowed:
                matrix_illegal += 1
                check(after["application"]["stage"] == before["application"]["stage"],
                      f"非法流转 {src}->{dst} 不改变原状态")
                check(len(after["events"]) == len(before["events"]),
                      f"非法流转 {src}->{dst} 不写事件")
    check(matrix_mismatch == 0, "7x7 状态机矩阵全部符合规则", f"不符 {matrix_mismatch} 项")
    check(matrix_illegal >= 15, "矩阵覆盖足够非法流转", str(matrix_illegal))

    matrix = call("POST", "/api/jobs", {
        "company": "矩阵公司", "jobTitle": "测试工程师", "city": "南京", "jdRaw": matrix_jd
    })
    mid = matrix["data"]["application"]["id"]
    call("PATCH", f"/api/applications/{mid}/stage", {"stage": "OFFER"})
    offer = call("GET", f"/api/applications/{mid}")["data"]
    check(offer["application"]["stage"] == "OFFER", "跨阶段推进至 OFFER 成功")
    check(len(offer["events"]) == 2 and offer["events"][-1]["toStage"] == "OFFER",
          "跨阶段推进只写一条变更事件", str([(e["fromStage"], e["toStage"]) for e in offer["events"]]))

    # ---------- 3. 极端分页与参数 ----------
    for qs in ["page=-1&size=10", "page=0&size=10", "page=999999&size=10",
               "page=1&size=0", "page=1&size=-5", "page=1&size=1000",
               "page=abc&size=xyz", "sortBy=unknown&order=weird"]:
        r = call("GET", "/api/jobs?" + qs, expect=(0, 400))
        check(r is not None and isinstance(r.get("data"), (dict, list)), f"岗位分页参数安全 {qs}", str(r)[:120] if r else "")
    for qs in ["page=-3&size=20", "page=1&size=999", "stage=NO_SUCH_STAGE&q=%"]:
        r = call("GET", "/api/applications?" + qs, expect=(0, 400))
        check(r is not None, f"看板分页参数安全 {qs}")

    # ---------- 4. 特殊字符与 SQL 注入 ----------
    weird = "星河' OR 1=1 -- %_! \n\t <script>alert(1)</script> 🚀"
    wj = call("POST", "/api/jobs", {
        "company": "注入测试公司", "jobTitle": weird, "city": "北京",
        "sourceUrl": "https://example.com/?a=1&b=%27", "jdRaw": jd
    })
    wid = wj["data"]["job"]["id"]
    check(wj["data"]["job"]["jobTitle"] == weird, "特殊字符标题原样保存")
    for needle in ["' OR 1=1", "%", "_", "!", "🚀", "<script>"]:
        sr = call("GET", "/api/jobs?q=" + urllib.parse.quote(needle))
        titles = [x.get("jobTitle") for x in as_list(sr["data"])]
        check(any(weird in (t or "") for t in titles), f"LIKE 转义检索命中 {needle!r}", str(titles[:3]))
    sr_all = call("GET", "/api/jobs?q=" + urllib.parse.quote("' OR 1=1 --"))
    check(len(as_list(sr_all["data"])) >= 1, "注入串不会清空正常结果")
    check(call("POST", "/api/auth/register", {
        "username": "long_" + uuid.uuid4().hex[:8], "password": "Exp@123456", "nickname": "测" * 80
    }, expect=(400,)) is not None, "超长昵称被拒绝")

    # ---------- 5. 面试时间与结果边界 ----------
    bad_itvs = [
        {"interviewTime": "not-a-date"},
        {"interviewTime": "2020-01-01T09:00:00"},
        {"interviewTime": "2099-01-01T09:00:00", "result": "NO_SUCH_RESULT"},
        {"interviewTime": "2099-01-01T09:00:00", "roundNo": 0},
        {"interviewTime": "2099-01-01T09:00:00", "roundNo": 100},
        {"interviewTime": "2099-01-01T09:00:00", "format": "面" * 100},
        {},
    ]
    for payload in bad_itvs:
        r = call("POST", f"/api/applications/{mid}/interviews", payload, expect=(0, 400))
        check(r is not None, f"非法面试输入被处理 {json.dumps(payload, ensure_ascii=False)[:60]}")

    # ---------- 6. 幂等与重复操作 ----------
    call("PATCH", f"/api/resumes/{rid}/default")
    call("PATCH", f"/api/resumes/{rid}/default")
    defaults = [x for x in call("GET", "/api/resumes")["data"] if x.get("isDefault") in (1, True)]
    check(len(defaults) == 1, "重复设为默认简历仍唯一", str(defaults))
    before_q = len(call("GET", f"/api/jobs/{jid}/questions")["data"])
    call("POST", f"/api/jobs/{jid}/questions/generate")
    after_q = len(call("GET", f"/api/jobs/{jid}/questions")["data"])
    check(before_q == after_q, "重复生成面试题保持幂等", f"{before_q} -> {after_q}")

    # ---------- 7. 真实岗位抽样分析（读取爬虫落盘的 24365 数据，写入临时账号） ----------
    data_file = os.path.join(ROOT, "tools", "crawler", "data", "ncss_engineering_jobs.json")
    real_jobs = json.load(open(data_file, encoding="utf-8"))["jobs"]
    check(len(real_jobs) >= 49, "真实 24365 岗位数据可用", str(len(real_jobs)))
    checked = 0
    for item in real_jobs[:5]:
        sample = call("POST", "/api/jobs", {
            "company": item["company"], "jobTitle": item["title"], "city": item["city"],
            "salaryMin": item.get("salary_min"), "salaryMax": item.get("salary_max"),
            "sourceUrl": item.get("source_url"), "jdRaw": item["jd_raw"]
        })
        sjid = sample["data"]["job"]["id"]
        res = call("POST", f"/api/jobs/{sjid}/analyze", {"resumeId": rid})
        an = wait_analysis(res["data"]["analysisId"])
        if not an:
            check(False, f"真实岗位分析完成 {item['company']}", "超时")
            continue
        score = an.get("totalScore")
        check(an["status"] == "SUCCESS" and isinstance(score, (int, float)) and 0 <= score <= 100,
              f"真实岗位分数有效 {item['company']}", str(score))
        check(len(an.get("items") or []) == len(sample["data"].get("requirements") or []),
              f"真实岗位证据项与要求数一致 {item['company']}",
              f"{len(an.get('items') or [])} vs {len(sample['data'].get('requirements') or [])}")
        bad_evidence = [x for x in an.get("items", [])
                        if x.get("matchLevel") == "MATCH" and not (x.get("evidenceQuote") or "").strip()]
        check(not bad_evidence, f"真实岗位 MATCH 均有证据 {item['company']}", str(bad_evidence[:2]))
        unchecked = [x for x in an.get("items", [])
                     if x.get("matchLevel") == "MATCH" and x.get("evidenceVerified") != 1]
        check(not unchecked, f"真实岗位 MATCH 证据均已回验 {item['company']}", str(unchecked[:2]))
        checked += 1
    check(checked == 5, "真实岗位抽样分析数", str(checked))

    passed = sum(1 for c in CHECKS if c[1])
    print(f"\n探索性断言: {len(CHECKS)}  通过: {passed}  失败: {len(CHECKS) - passed}")
    if FAILURES:
        print("\n失败明细:")
        for f in FAILURES:
            print("  " + f)
        return 1
    print("全部通过：越权隔离、状态机矩阵、极端分页、特殊字符、面试边界与真实岗位分析均正常。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
