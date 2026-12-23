#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""岗位雷达边界与异常路径探索测试。

覆盖：新账号空态、注册登录边界、JWT 篡改、简历边界与删除、JD 检索通配符、
岗位删除级联、面试/投递边界、错误处理、XSS 字符存储等。
运行前启动后端 http://localhost:8080。使用临时账号。
用法：python tools/api_edge_test.py
"""
import json
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid

BASE = "http://localhost:8080"
TOKEN = None
RESULTS = []
FAILURES = []


def raw_call(method, path, body=None, token=..., headers_extra=None, content_type=None):
    headers = {}
    tk = TOKEN if token is ... else token
    if tk:
        headers["Authorization"] = "Bearer " + tk
    data = None
    if body is not None and not isinstance(body, (bytes, bytearray)):
        data = json.dumps(body, ensure_ascii=False).encode("utf-8")
        headers["Content-Type"] = "application/json; charset=utf-8"
    elif isinstance(body, (bytes, bytearray)):
        data = body
    if content_type:
        headers["Content-Type"] = content_type
    if headers_extra:
        headers.update(headers_extra)
    req = urllib.request.Request(BASE + path, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=25) as r:
            text = r.read().decode("utf-8", "replace")
            status = r.status
    except urllib.error.HTTPError as e:
        text = e.read().decode("utf-8", "replace")
        status = e.code
    except Exception as e:
        return 0, None, str(e)
    try:
        return status, json.loads(text), text
    except ValueError:
        return status, None, text


def api(method, path, body=None, token=..., expect=(0,), content_type=None):
    status, payload, text = raw_call(method, path, body, token, content_type=content_type)
    code = payload.get("code") if isinstance(payload, dict) else None
    allowed = set(expect if isinstance(expect, (tuple, list, set)) else (expect,))
    ok = status < 500 and "Unhandled exception" not in text and code in allowed
    label = f"{method} {path}"
    RESULTS.append((label, ok, status, code))
    if not ok:
        FAILURES.append(f"{label}: HTTP {status}, code {code}, 期望 {allowed} -> {text[:200]}")
    return payload


def check(cond, label, detail=""):
    RESULTS.append((label, bool(cond), 0, 0))
    if not cond:
        FAILURES.append(f"[断言] {label}: {detail}")


def new_user(prefix):
    name = prefix + "_" + uuid.uuid4().hex[:9]
    api("POST", "/api/auth/register", {"username": name, "password": "Edge@123456", "nickname": "边界测试"})
    r = api("POST", "/api/auth/login", {"username": name, "password": "Edge@123456"})
    return name, r["data"]["token"], r["data"]["user"]


def main():
    global TOKEN
    # A. 新账号空态
    name, TOKEN, user = new_user("empty")
    for p in ["/api/jobs", "/api/applications", "/api/resumes", "/api/interviews",
              "/api/dashboard/workbench", "/api/dashboard/insights", "/api/admin/skills"]:
        r = api("GET", p, expect=(0, 403))
        check(r is not None and r.get("code") in (0, 403), f"空态访问 {p}", str(r)[:120])
    wb = api("GET", "/api/dashboard/workbench")
    check(wb["data"]["stats"]["activeApplications"] == 0, "空态看板统计为 0", str(wb["data"]["stats"]))
    ins = api("GET", "/api/dashboard/insights")
    check(ins["data"]["trend"]["values"] == [0] * 14, "空态趋势 14 天补零", str(ins["data"]["trend"]["values"]))

    # B. 注册 / 登录 / JWT 边界
    api("POST", "/api/auth/register", {"username": name, "password": "Edge@123456"}, expect=400)
    api("POST", "/api/auth/register", {"username": "ab", "password": "Edge@123456"}, expect=400)
    api("POST", "/api/auth/register", {"username": "x" * 21, "password": "Edge@123456"}, expect=400)
    api("POST", "/api/auth/register", {"username": "validname1", "password": "123"}, expect=400)
    api("POST", "/api/auth/login", {"username": name, "password": "wrong-password"}, expect=400)
    tampered = TOKEN[:-3] + ("a" if TOKEN[-3] != "a" else "b") + TOKEN[-2:]
    api("GET", "/api/auth/me", token=tampered, expect=401)
    api("GET", "/api/auth/me", token="garbage.token.value", expect=401)
    api("GET", "/api/jobs/abc", expect=(400, 404))
    api("GET", "/api/nope/nope", expect=404)
    api("DELETE", "/api/auth/me", expect=(405, 404))
    api("POST", "/api/jobs", body=b"{bad json", content_type="application/json", expect=400)
    api("POST", "/api/jobs", body=b"hello", content_type="text/plain", expect=415)
    api("POST", "/api/jobs", expect=(400, 415))
    api("POST", "/api/jobs", {"company": "A", "jobTitle": "B", "jdRaw": "岗位要求：熟悉 Java 开发与 MySQL 数据库。", "salaryMin": "abc"}, expect=400)

    # C. 简历边界
    api("POST", "/api/resumes/text", {"title": "t", "rawText": "a" * 19}, expect=400)
    api("POST", "/api/resumes/text", {"title": "t" * 121, "rawText": "a" * 30}, expect=400)
    r20 = api("POST", "/api/resumes/text", {"title": "20字边界", "rawText": "a" * 20})
    check(r20 and r20.get("data"), "20 字边界简历可创建", str(r20)[:100])
    if r20 and r20.get("data"):
        api("DELETE", f"/api/resumes/{r20['data']['id']}")
    long_res = api("POST", "/api/resumes/text", {"title": "超长文本", "rawText": "b" * 20001}, expect=400)
    check(long_res is not None and long_res.get("code") == 400, "20001 字简历被拒绝", str(long_res)[:120])

    # 创建一份默认简历并检查删除后默认状态
    rd = api("POST", "/api/resumes/text", {"title": "主简历", "rawText": "计算机本科，熟悉 Java、MySQL、Spring Boot，参与过课程项目开发。"})
    rdid = rd["data"]["id"]
    lst = api("GET", "/api/resumes")["data"]
    check(any(x["id"] == rdid and x.get("isDefault") in (1, True) for x in lst), "首份简历自动设为默认", str([(x["id"], x["isDefault"]) for x in lst]))
    api("POST", f"/api/resumes/{rdid}/versions", {"title": "副本"})
    api("DELETE", f"/api/resumes/{rdid}", expect=(0, 400))
    left = api("GET", "/api/resumes")["data"]
    defaults = [x for x in left if x.get("isDefault") in (1, True)]
    check(len(left) <= 1, "删除默认简历后列表一致", str([(x["id"], x["isDefault"]) for x in left]))

    # 重新建默认简历用于后续
    rd2 = api("POST", "/api/resumes/text", {"title": "主简历2", "rawText": "计算机本科，熟悉 Java、MySQL、Spring Boot，参与过课程项目开发。"})
    rid = rd2["data"]["id"]
    api("POST", "/api/resumes/99999999/versions", {"title": "x"}, expect=404)
    api("PATCH", "/api/resumes/99999999/default", expect=404)
    api("DELETE", "/api/resumes/99999999", expect=404)

    # D. 岗位检索与通配符、阶段过滤、边界
    for idx, (co, title) in enumerate([("甲科技", "Java开发"), ("乙信息", "测试工程师"), ("丙网络", "前端开发")], 1):
        api("POST", "/api/jobs", {"company": co, "jobTitle": title, "city": "杭州",
                                  "jdRaw": "岗位要求：本科及以上学历，熟悉 Java、MySQL、Spring Boot，有项目经验优先。"})
    pct = api("GET", "/api/jobs?q=" + urllib.parse.quote("%"))
    check(len(pct["data"]) == 0, "搜索 % 不应当匹配全部岗位", f"命中 {len(pct['data'])} 条")
    und = api("GET", "/api/jobs?q=" + urllib.parse.quote("_"))
    check(len(und["data"]) == 0, "搜索 _ 不应当匹配任意字符", f"命中 {len(und['data'])} 条")
    bs = api("GET", "/api/jobs?q=" + urllib.parse.quote("\\"))
    check(len(bs["data"]) == 0, "搜索反斜杠不报错且不匹配全部", f"命中 {len(bs['data'])} 条")
    hit = api("GET", "/api/jobs?q=" + urllib.parse.quote("甲科技"))
    check(len(hit["data"]) == 1, "正常关键词检索命中 1 条", f"命中 {len(hit['data'])} 条")
    bad_stage = api("GET", "/api/jobs?stage=NOT_A_STAGE", expect=(0, 400))
    check(bad_stage is not None and bad_stage.get("code") in (0, 400), "非法阶段过滤不报 500")
    api("POST", "/api/jobs", {"company": "边界", "jobTitle": "JD3万", "jdRaw": "要" * 30001}, expect=400)

    # E. 岗位级联删除（带分析、准备题、面试）
    job = api("POST", "/api/jobs", {"company": "级联测试", "jobTitle": "后端", "city": "北京",
                                    "jdRaw": "岗位要求：本科及以上学历，熟悉 Java、MySQL，有 JUnit 单元测试经验。"})
    jid = job["data"]["job"]["id"]
    aid = api("POST", f"/api/jobs/{jid}/analyze", {"resumeId": rid})["data"]["analysisId"]
    for _ in range(60):
        a = api("GET", f"/api/analyses/{aid}")
        if a["data"]["status"] != "PROCESSING":
            break
        time.sleep(0.2)
    q1 = api("POST", f"/api/jobs/{jid}/questions/generate")["data"]
    q2 = api("POST", f"/api/jobs/{jid}/questions/generate")["data"]
    check(len(q1) == len(q2), "重复生成准备题不累积", f"{len(q1)} -> {len(q2)}")
    app_id = job["data"]["application"]["id"]
    api("POST", f"/api/applications/{app_id}/interviews", {"roundNo": 1, "interviewTime": "2099-02-02T10:00:00"})
    api("DELETE", f"/api/jobs/{jid}")
    api("GET", f"/api/jobs/{jid}", expect=404)
    api("GET", f"/api/applications/{app_id}", expect=404)
    api("GET", f"/api/analyses/{aid}", expect=404)

    # F. 投递与面试边界
    job2 = api("POST", "/api/jobs", {"company": "流程测试", "jobTitle": "后端", "city": "上海",
                                     "jdRaw": "岗位要求：本科及以上学历，熟悉 Java、MySQL，有项目经验。"})
    jid2 = job2["data"]["job"]["id"]
    app2 = job2["data"]["application"]["id"]
    api("PATCH", f"/api/applications/{app2}/stage", {"stage": "applied"})
    check(api("GET", f"/api/applications/{app2}")["data"]["application"]["stage"] == "APPLIED", "小写阶段名归一化")
    api("PATCH", f"/api/applications/{app2}/stage", {"stage": "APPLIED"})
    evs = api("GET", f"/api/applications/{app2}")["data"]["events"]
    check(len(evs) == 2, "同阶段重复流转不追加事件", str(len(evs)))
    api("PATCH", f"/api/applications/{app2}", {"resumeId": 99999999}, expect=400)
    r = api("PATCH", f"/api/applications/{app2}", {"clearNextAction": False})
    check(r["data"]["application"]["nextActionAt"] is None, "clearNextAction=false 不误清")
    api("PUT", "/api/interviews/99999999", {"interviewTime": "2099-01-01T10:00:00"}, expect=404)
    api("DELETE", "/api/interviews/99999999", expect=404)
    api("DELETE", "/api/questions/99999999", expect=404)
    # 终止态添加面试不自动改阶段
    api("PATCH", f"/api/applications/{app2}/stage", {"stage": "WITHDRAWN", "closedReason": "换方向"})
    r = api("POST", f"/api/applications/{app2}/interviews", {"interviewTime": "2099-03-03T10:00:00"})
    check(r["data"]["application"]["stage"] == "WITHDRAWN", "终止态添加面试不自动推进", r["data"]["application"]["stage"])

    # G. XSS 字符原样存储（前端负责转义）
    xss = '<script>alert("x")</script>'
    jx = api("POST", "/api/jobs", {"company": xss, "jobTitle": "安全测试", "city": "北京",
                                   "jdRaw": "岗位要求：本科及以上学历，熟悉 Java、MySQL 与基础安全规范。"})
    check(jx["data"]["job"]["company"] == xss, "特殊字符原样存储", str(jx["data"]["job"]["company"]))
    api("PATCH", "/api/auth/profile", {"nickname": "😀" * 25})
    me = api("GET", "/api/auth/me")
    check(me["data"]["nickname"].startswith("😀"), "Emoji 昵称可保存", str(me["data"]["nickname"])[:20])

    passed = sum(1 for r in RESULTS if r[1])
    print(f"\n边界检查: {len(RESULTS)}  通过: {passed}  失败: {len(RESULTS) - passed}")
    for name_, ok, status, code in RESULTS:
        if not ok:
            print(f"  FAIL {name_}: HTTP {status}, code {code}")
    if FAILURES:
        print("\n失败明细:")
        for f in FAILURES:
            print("  " + f)
        return 1
    print("全部通过：空态、鉴权、边界、级联与特殊字符均正常。")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
