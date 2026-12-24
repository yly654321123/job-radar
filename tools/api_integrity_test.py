#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""岗位雷达一致性 / 并发 / 缓存与前后端接口契约测试。

覆盖：
1. 前后端 API 路由契约（前端 api/index.js 调用是否都能在后端控制器找到）
2. 分析缓存命中与requirements修改后的缓存失效
3. 并发触发匹配分析的去重（同一岗位+简历只应产生一个分析任务）
4. 并发推进同一投递阶段不产生重复事件
5. 简历多版本单调递增、默认简历唯一
6. 投递下一步提醒的设置与清除

运行前启动后端 http://localhost:8080；使用临时账号，不影响演示数据。
用法：python tools/api_integrity_test.py
"""
import concurrent.futures
import json
import os
import re
import sys
import urllib.error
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


def wait_analysis(analysis_id, timeout=15):
    deadline = __import__("time").time() + timeout
    while __import__("time").time() < deadline:
        r = call("GET", f"/api/analyses/{analysis_id}")
        if r and r.get("data") and r["data"].get("status") != "PROCESSING":
            return r["data"]
        __import__("time").sleep(0.2)
    return None


def audit_route_contract():
    """静态比对前端 api/index.js 中的方法与后端 Controller 映射。"""
    api_file = os.path.join(ROOT, "frontend", "src", "api", "index.js")
    ctrl_dir = os.path.join(ROOT, "backend", "src", "main", "java", "com", "jobradar", "controller")
    src = open(api_file, encoding="utf-8").read()
    frontend = set()
    for m in re.finditer(r"http\.(get|post|put|patch|delete)\(\s*[`'\"](\/[^`'\"]*)", src):
        method, path = m.group(1).upper(), m.group(2)
        clean = path.split("?")[0]
        clean = re.sub(r"\$\{[^}]+\}", "*", clean)
        # 只保留方法+路径的最后两段签名，便于与后端 @RequestMapping + @*Mapping 比对
        frontend.add((method, "/api" + clean))

    backend = set()
    for fname in os.listdir(ctrl_dir):
        if not fname.endswith("Controller.java"):
            continue
        text = open(os.path.join(ctrl_dir, fname), encoding="utf-8").read()
        base = re.search(r'@RequestMapping\("([^"]+)"\)', text)
        prefix = base.group(1) if base else ""
        for m in re.finditer(r'@(Get|Post|Put|Patch|Delete)Mapping(?:\(\s*"([^"]*)"\s*\))?', text):
            method = m.group(1).upper()
            sub = m.group(2) or ""
            backend.add((method, prefix + sub))

    def matches(f_method, f_path):
        f_parts = [p for p in f_path.split("/") if p]
        for b_method, b_path in backend:
            if b_method != f_method:
                continue
            b_parts = [p for p in b_path.split("/") if p]
            if len(f_parts) != len(b_parts):
                continue
            if all(fp == bp or fp == "*" or bp.startswith("{") for fp, bp in zip(f_parts, b_parts)):
                return True
        return False

    missing = [f"{m} {p}" for m, p in sorted(frontend) if not matches(m, p)]
    check(len(frontend) >= 30, "前端 API 定义完整", f"共 {len(frontend)} 个端点")
    check(not missing, "前端所有 API 调用均能匹配后端控制器", "; ".join(missing))


def main():
    global TOKEN
    audit_route_contract()

    username = "integ_" + uuid.uuid4().hex[:10]
    call("POST", "/api/auth/register", {"username": username, "password": "Int@123456", "nickname": "一致性测试"})
    TOKEN = call("POST", "/api/auth/login", {"username": username, "password": "Int@123456"})["data"]["token"]

    resume = call("POST", "/api/resumes/text", {
        "title": "一致性测试简历",
        "rawText": "姓名：王工，计算机科学与技术本科。\n项目：使用 Java、Spring Boot 和 MySQL 开发订单匹配系统，使用 JUnit 做单元测试。\n熟悉 Git、Python 与 Linux。"
    })
    rid = resume["data"]["id"]

    # 1. 分析缓存命中与要求修改后的失效
    jd = "岗位要求：\n1. 本科及以上学历，计算机相关专业；\n2. 熟悉 Java 与 Spring Boot；\n3. 熟悉 MySQL 数据库设计；\n4. 有 JUnit 单元测试经验。"
    job = call("POST", "/api/jobs", {"company": "缓存测试公司", "jobTitle": "Java开发", "city": "杭州", "jdRaw": jd})
    jid = job["data"]["job"]["id"]
    first = call("POST", f"/api/jobs/{jid}/analyze", {"resumeId": rid})
    a1 = first["data"]["analysisId"]
    d1 = wait_analysis(a1)
    check(d1 is not None and d1["status"] == "SUCCESS", "首次分析成功", str(a1))
    again = call("POST", f"/api/jobs/{jid}/analyze", {"resumeId": rid})
    check(again["data"]["cached"] is True and again["data"]["analysisId"] == a1, "重复分析命中缓存", str(again["data"]))

    reqs = job["data"]["requirements"]
    reqs.append({"reqType": "MUST", "category": "SKILL", "skill": "Redis", "content": "熟悉 Redis 缓存设计", "weight": 4.0})
    call("PUT", f"/api/jobs/{jid}/requirements", {"requirements": reqs})
    after_edit = call("POST", f"/api/jobs/{jid}/analyze", {"resumeId": rid})
    a2 = after_edit["data"]["analysisId"]
    d2 = wait_analysis(a2)
    check(after_edit["data"]["cached"] is False and a2 != a1, "修改岗位要求后缓存失效", str(after_edit["data"]))
    check(len(d2["items"]) == len(d1["items"]) + 1, "新分析包含新增要求", f"{len(d1['items'])} -> {len(d2['items'])}")

    # 2. 并发分析去重
    conc_job = call("POST", "/api/jobs", {"company": "并发测试公司", "jobTitle": "后端开发", "jdRaw": jd})
    cid = conc_job["data"]["job"]["id"]
    with concurrent.futures.ThreadPoolExecutor(max_workers=5) as pool:
        results = list(pool.map(lambda _: call("POST", f"/api/jobs/{cid}/analyze", {"resumeId": rid}), range(5)))
    ids = {r["data"]["analysisId"] for r in results if r and r.get("data")}
    check(len(ids) == 1, "5 次并发分析去重为同一任务", str(ids))
    wait_analysis(next(iter(ids)))

    # 3. 并发推进同一投递阶段
    app_id = conc_job["data"]["application"]["id"]
    with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:
        stages = list(pool.map(lambda _: call("PATCH", f"/api/applications/{app_id}/stage", {"stage": "APPLIED"}, expect=(0, 400)), range(3)))
    codes = [s.get("code") if s else None for s in stages]
    check(all(c in (0, 400) for c in codes) and 0 in codes,
          "3 次并发推进无 500 且至少一次生效", str(codes))
    detail = call("GET", f"/api/applications/{app_id}")
    applied_events = [e for e in detail["data"]["events"] if e.get("toStage") == "APPLIED"]
    check(len(applied_events) == 1, "并发推进未产生重复事件", str(len(applied_events)))

    # 4. 简历多版本单调递增与默认唯一
    versions = []
    for v in range(2, 5):
        r = call("POST", f"/api/resumes/{rid}/versions", {"title": f"版本{v}"})
        versions.append(r["data"]["versionNo"])
    check(versions == [2, 3, 4], "简历版本号单调递增", str(versions))
    call("PATCH", f"/api/resumes/{rid}/default")
    lst = call("GET", "/api/resumes")["data"]
    defaults = [x for x in lst if x.get("isDefault") in (1, True)]
    check(len(defaults) == 1 and defaults[0]["id"] == rid, "默认简历唯一且可切换", str([(x["id"], x["isDefault"]) for x in lst]))
    v3 = next((x["id"] for x in lst if x.get("versionNo") == 3), None)
    if v3:
        call("DELETE", f"/api/resumes/{v3}")

    # 5. 下一步提醒设置与清除
    call("PATCH", f"/api/applications/{app_id}", {"nextActionAt": "2099-05-01T09:00:00", "nextActionNote": "投递后跟进"})
    set_state = call("GET", f"/api/applications/{app_id}")["data"]["application"]
    check(set_state.get("nextActionAt") and set_state.get("nextActionNote") == "投递后跟进", "下一步提醒已设置", str(set_state))
    call("PATCH", f"/api/applications/{app_id}", {"clearNextAction": True})
    cleared = call("GET", f"/api/applications/{app_id}")["data"]["application"]
    check(cleared.get("nextActionAt") is None, "下一步提醒已清除", str(cleared.get("nextActionAt")))

    # 6. 并发预约同一轮面试：不得死锁 500，也不得产生重复日程
    itv_job = call("POST", "/api/jobs", {
        "company": "并发面试公司", "jobTitle": "后端开发", "jdRaw": jd
    })
    iapp = itv_job["data"]["application"]["id"]
    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
        itv_results = list(pool.map(
            lambda _: call("POST", f"/api/applications/{iapp}/interviews",
                           {"interviewTime": "2099-08-01T10:00:00", "roundNo": 1}, expect=(0, 400)),
            range(4)))
    itv_codes = [r.get("code") if r else None for r in itv_results]
    check(all(c in (0, 400) for c in itv_codes) and itv_codes.count(0) == 1,
          "4 次并发预约面试仅一次成功且无 500", str(itv_codes))
    itv_detail = call("GET", f"/api/applications/{iapp}")["data"]
    check(len(itv_detail["interviews"]) == 1, "并发预约未产生重复面试日程", str(itv_detail["interviews"]))
    check([e for e in itv_detail["events"] if e["toStage"] == "INTERVIEW"].__len__() == 1,
          "自动推进面试阶段只写一条事件")

    passed = sum(1 for c in CHECKS if c[1])
    print(f"\n一致性断言: {len(CHECKS)}  通过: {passed}  失败: {len(CHECKS) - passed}")
    if FAILURES:
        print("\n失败明细:")
        for f in FAILURES:
            print("  " + f)
        return 1
    print("全部通过：接口契约、缓存失效、并发去重、版本与提醒状态均正常。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
