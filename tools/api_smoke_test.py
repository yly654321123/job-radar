#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""岗位雷达端到端接口冒烟 / 异常输入测试。

运行前需启动后端 http://localhost:8080。
用法：python tools/api_smoke_test.py [--base http://localhost:8080]

说明：本系统业务错误通过响应体 code 返回（0=成功，400/401/404/405=业务错误），
HTTP 状态码仅在鉴权拦截等场景下为非 200。本脚本同时校验 HTTP 状态与业务 code，
确保任何参数都不触发 500 或 "Unhandled exception"。

测试会注册一个临时账号，所有数据仅属于该账号，不触碰演示账号数据。
"""
import argparse
import json
import sys
import urllib.error
import urllib.parse
import urllib.request
import uuid

BASE = "http://localhost:8080"
TOKEN = None
CASES = []
FAILURES = []


def call(method, path, body=None, form=None, expect=(0,), expect_http=None, label=""):
    """发起一次 API 请求，校验 HTTP 状态与业务 code。"""
    global TOKEN
    url = BASE + path
    headers = {}
    if TOKEN:
        headers["Authorization"] = "Bearer " + TOKEN
    data = None
    if form is not None:
        boundary = "----JobRadarQA" + uuid.uuid4().hex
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
        with urllib.request.urlopen(req, timeout=20) as resp:
            status = resp.status
            text = resp.read().decode("utf-8", "replace")
    except urllib.error.HTTPError as e:
        status = e.code
        text = e.read().decode("utf-8", "replace")
    except Exception as e:
        FAILURES.append(f"[{label or method + ' ' + path}] 请求异常: {e}")
        return None

    allowed = set(expect if isinstance(expect, (tuple, list, set)) else (expect,))
    ok = True
    detail = ""
    if status >= 500:
        ok = False
        detail = f"服务端 500: {text[:220]}"
    if "Unhandled exception" in text or "Internal Server Error" in text:
        ok = False
        detail = f"出现未处理异常: {text[:220]}"
    try:
        payload = json.loads(text)
    except ValueError:
        payload = None
    biz = payload.get("code") if isinstance(payload, dict) else None
    if biz is not None:
        if biz not in allowed:
            ok = False
            detail = f"期望业务 code {allowed}，实际 {biz}: {text[:220]}"
    elif expect_http is not None:
        if status not in (expect_http if isinstance(expect_http, (tuple, list, set)) else (expect_http,)):
            ok = False
            detail = f"期望 HTTP {expect_http}，实际 {status}: {text[:220]}"
    else:
        ok = False
        detail = f"非 JSON 响应: {text[:220]}"

    CASES.append((label or f"{method} {path}", status, biz, ok, detail))
    if not ok:
        FAILURES.append(f"[{label or method + ' ' + path}] {detail}")
    return payload


def minimal_pdf(text):
    """生成一份仅含一行英文文本的最小合法 PDF，用于验证 PDF 简历上传链路。"""
    stream = f"BT /F1 12 Tf 72 720 Td ({text}) Tj ET".encode("ascii")
    objs = [
        b"<< /Type /Catalog /Pages 2 0 R >>",
        b"<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
        b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>",
        b"<< /Length " + str(len(stream)).encode("ascii") + b" >> stream\n" + stream + b"\nendstream",
        b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
    ]
    out = bytearray(b"%PDF-1.4\n")
    offsets = []
    for i, obj in enumerate(objs, 1):
        offsets.append(len(out))
        out += f"{i} 0 obj\n".encode("ascii") + obj + b"\nendobj\n"
    xref = len(out)
    out += f"xref\n0 {len(objs) + 1}\n".encode("ascii")
    out += b"0000000000 65535 f \n"
    for off in offsets:
        out += f"{off:010d} 00000 n \n".encode("ascii")
    out += f"trailer\n<< /Size {len(objs) + 1} /Root 1 0 R >>\nstartxref\n{xref}\n%%EOF\n".encode("ascii")
    return bytes(out)


def main():
    global TOKEN, BASE
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default=BASE)
    args = ap.parse_args()
    BASE = args.base.rstrip("/")

    suffix = uuid.uuid4().hex[:10]
    username = "qa_" + suffix
    call("POST", "/api/auth/register", {"username": username, "password": "Qa@123456", "nickname": "QA测试"},
         label="注册临时账号")
    login = call("POST", "/api/auth/login", {"username": username, "password": "Qa@123456"},
                 label="登录")
    if not login or not login.get("data") or "token" not in login["data"]:
        print("登录失败，无法继续测试")
        return 1
    TOKEN = login["data"]["token"]
    call("GET", "/api/auth/me", label="获取当前用户")

    # 1. 个人资料边界
    call("PATCH", "/api/auth/profile", {"expectedSalaryMin": "-5"}, expect=400, label="资料-负数薪资")
    call("PATCH", "/api/auth/profile", {"expectedSalaryMin": "30", "expectedSalaryMax": "10"}, expect=400, label="资料-薪资上下限颠倒")
    call("PATCH", "/api/auth/profile", {"expectedSalaryMin": "abc"}, expect=400, label="资料-薪资非数字")
    call("PATCH", "/api/auth/profile", {"nickname": "x" * 60}, expect=400, label="资料-昵称超长")
    call("PATCH", "/api/auth/profile", {"expectedSalaryMin": "10", "expectedSalaryMax": "20"}, label="资料-正常更新")
    call("PATCH", "/api/auth/profile", {"expectedSalaryMin": "", "expectedSalaryMax": ""}, label="资料-清空薪资")

    # 2. 简历版本与边界
    call("POST", "/api/resumes/text", {"title": "t", "rawText": "太短"}, expect=400, label="简历-文本过短")
    resume = call("POST", "/api/resumes/text", {
        "title": "QA简历",
        "rawText": "张三，计算机科学与技术本科。\n项目：基于 Spring Boot 和 Vue 3 的岗位匹配系统，使用 MySQL 存储数据，JUnit 做单元测试。\n熟悉 Java、Python、SQL。"
    }, label="简历-创建")
    rid = resume["data"]["id"] if resume and resume.get("data") else None
    call("GET", "/api/resumes", label="简历-列表")
    if rid:
        call("GET", f"/api/resumes/{rid}", label="简历-详情")
        v2 = call("POST", f"/api/resumes/{rid}/versions", {"title": "QA简历v2"}, label="简历-另存新版本")
        call("PATCH", f"/api/resumes/{rid}/default", label="简历-设为默认")
        if v2 and v2.get("data") and v2["data"].get("id"):
            call("DELETE", f"/api/resumes/{v2['data']['id']}", label="简历-删除新版本")
    call("POST", "/api/resumes/upload", form={"file": ("bad.txt", "hello", "text/plain")},
         expect=(0, 400), label="简历-上传非PDF")
    call("POST", "/api/resumes/upload", form={},
         expect=400, label="简历-上传缺少文件字段")
    call("POST", "/api/resumes/upload",
         form={"file": ("resume.pdf", minimal_pdf("Zhang San Java Spring Boot MySQL JUnit Python SQL"), "application/pdf")},
         label="简历-上传合法PDF")

    # 3. 岗位 CRUD / 检索 / 解析 / 分析
    call("GET", "/api/jobs?q=%", label="岗位-含百分号检索")
    call("GET", "/api/jobs?q=" + urllib.parse.quote("Java' OR 1=1 --"), label="岗位-类SQL注入检索")
    call("GET", "/api/jobs?page=0&size=99999", expect=(0, 400), label="岗位-极端分页")
    call("POST", "/api/jobs", {"company": "A", "jobTitle": "B", "jdRaw": "太短"}, expect=400, label="岗位-JD过短")
    call("POST", "/api/jobs", {"company": "A", "jobTitle": "B", "salaryMin": 50, "salaryMax": 10, "jdRaw": "岗位要求：熟悉 Java 和 Spring Boot，本科及以上学历，三年以上后端开发经验。"},
         expect=400, label="岗位-薪资上下限颠倒")
    jd = ("岗位名称：Java后端开发工程师\n"
          "岗位职责：负责业务系统设计与开发，使用 Spring Boot、MyBatis、MySQL。\n"
          "任职要求：\n1. 计算机相关专业本科及以上学历；\n"
          "2. 熟悉 Java 基础、多线程、JVM 调优；\n3. 熟悉 Spring Boot、Redis、消息队列；\n"
          "4. 有 JUnit 单元测试与 Git 协作经验优先。")
    job = call("POST", "/api/jobs", {"company": "测试科技", "jobTitle": "Java后端开发工程师",
                                     "city": "北京", "salaryMin": 15, "salaryMax": 25, "jdRaw": jd},
               label="岗位-创建")
    jid = job["data"]["job"]["id"] if job and job.get("data") and job["data"].get("job") else None
    call("GET", "/api/jobs/99999999", expect=404, label="岗位-不存在ID")
    if jid:
        call("GET", f"/api/jobs/{jid}", label="岗位-详情")
        call("PUT", f"/api/jobs/{jid}", {"salaryMin": 30, "salaryMax": 10}, expect=400, label="岗位-更新薪资非法")
        call("PUT", f"/api/jobs/{jid}", {"company": "测试科技2"}, label="岗位-正常更新")
        call("POST", f"/api/jobs/{jid}/parse", label="岗位-重新解析")
        call("PUT", f"/api/jobs/{jid}/requirements", {"requirements": [{"reqType": "BOGUS", "content": "x"}]},
             expect=(0, 400), label="岗位-非法要求类型")
        started = call("POST", f"/api/jobs/{jid}/analyze", {"resumeId": rid} if rid else {},
                       expect=(0, 400), label="岗位-触发匹配分析")
        if started and started.get("code") == 0 and started.get("data", {}).get("analysisId"):
            import time
            aid = started["data"]["analysisId"]
            deadline = time.time() + 15
            while time.time() < deadline:
                st = call("GET", f"/api/analyses/{aid}", expect=(0, 404))
                if st and st.get("code") == 0 and st["data"].get("status") != "PROCESSING":
                    break
                time.sleep(0.2)
        call("GET", f"/api/jobs/{jid}/questions", label="岗位-准备题列表")
        call("POST", f"/api/jobs/{jid}/questions/generate", label="岗位-生成准备题")

    # 4. 投递状态机 / 面试日程
    apps = call("GET", "/api/applications", label="投递-看板")
    app_id = None
    if apps and apps.get("data"):
        for a in apps["data"]:
            if a.get("jobId") == jid:
                app_id = a.get("id")
                break
    if app_id:
        call("GET", f"/api/applications/{app_id}", label="投递-详情")
        call("PATCH", f"/api/applications/{app_id}/stage", {"stage": "NOT_A_STAGE"}, expect=400, label="投递-非法阶段")
        call("PATCH", f"/api/applications/{app_id}", {"nextActionAt": "not-a-date"}, expect=400, label="投递-非法日期格式")
        call("PATCH", f"/api/applications/{app_id}", {"nextActionNote": "n" * 500}, label="投递-超长下一步说明")
        call("PATCH", f"/api/applications/{app_id}/stage", {"stage": "APPLIED", "note": "已投递"},
             label="投递-正常推进")
        call("PATCH", f"/api/applications/{app_id}/stage", {"stage": "OFFER"}, label="投递-允许跨阶段向前推进")
        call("PATCH", f"/api/applications/{app_id}/stage", {"stage": "TO_APPLY"}, expect=400, label="投递-禁止向后回退")
        call("POST", f"/api/applications/{app_id}/interviews", {"roundNo": 0, "interviewTime": None},
             expect=400, label="面试-非法轮次与空时间")
        iv = call("POST", f"/api/applications/{app_id}/interviews",
                  {"roundNo": 1, "interviewTime": "2099-01-01T10:00:00", "format": "视频面试"},
                  label="面试-新增")
        call("GET", "/api/interviews", label="面试-列表")
        if iv and iv.get("data") and iv["data"].get("interviews"):
            iid = iv["data"]["interviews"][-1]["id"]
            call("PUT", f"/api/interviews/{iid}",
                 {"interviewTime": "2099-01-01T10:00:00", "result": "INVALID"},
                 expect=400, label="面试-非法结果")
            call("PUT", f"/api/interviews/{iid}",
                 {"interviewTime": "2099-01-01T10:00:00", "result": "PASSED"},
                 label="面试-正常更新")
            call("DELETE", f"/api/interviews/{iid}", label="面试-删除")
        call("PATCH", f"/api/applications/{app_id}/stage", {"stage": "REJECTED", "closedReason": "岗位不匹配"},
             label="投递-标记未通过")
        call("PATCH", f"/api/applications/{app_id}", {"closedReason": "r" * 500}, label="投递-超长结束原因")

    # 5. 看板、数据复盘、鉴权
    call("GET", "/api/dashboard/workbench", label="看板-workbench")
    call("GET", "/api/dashboard/insights", label="看板-insights")
    call("GET", "/api/analyses/99999999", expect=404, label="分析-不存在ID")
    call("PATCH", "/api/questions/99999999", {"masteryStatus": "READY"}, expect=404, label="准备题-不存在ID")
    call("GET", "/api/applications/99999999", expect=404, label="投递-不存在ID")
    saved = TOKEN
    TOKEN = None
    call("GET", "/api/dashboard/workbench", expect=401, label="鉴权-未登录访问")
    TOKEN = saved

    # 6. 跨用户数据隔离（第二个账号不能读写第一个账号的数据）
    suffix2 = uuid.uuid4().hex[:10]
    other = "qa_" + suffix2
    call("POST", "/api/auth/register", {"username": other, "password": "Qa@123456"}, label="隔离-注册第二账号")
    other_login = call("POST", "/api/auth/login", {"username": other, "password": "Qa@123456"}, label="隔离-登录第二账号")
    TOKEN = other_login["data"]["token"] if other_login and other_login.get("data") else saved
    call("GET", "/api/jobs/99999999", expect=404, label="隔离-不存在岗位")
    if jid:
        call("GET", f"/api/jobs/{jid}", expect=404, label="隔离-读取他人岗位")
        call("PUT", f"/api/jobs/{jid}", {"company": "篡改"}, expect=404, label="隔离-修改他人岗位")
        call("DELETE", f"/api/jobs/{jid}", expect=404, label="隔离-删除他人岗位")
        call("POST", f"/api/jobs/{jid}/analyze", {}, expect=404, label="隔离-分析他人岗位")
    if rid:
        call("GET", f"/api/resumes/{rid}", expect=404, label="隔离-读取他人简历")
        call("DELETE", f"/api/resumes/{rid}", expect=404, label="隔离-删除他人简历")
    if app_id:
        call("GET", f"/api/applications/{app_id}", expect=404, label="隔离-读取他人投递")
        call("PATCH", f"/api/applications/{app_id}/stage", {"stage": "OFFER"}, expect=404, label="隔离-推进他人投递")
    TOKEN = saved

    total = len(CASES)
    passed = sum(1 for c in CASES if c[3])
    print(f"\n接口用例: {total}  通过: {passed}  失败: {total - passed}")
    for name, status, biz, ok, detail in CASES:
        if not ok:
            print(f"  FAIL {name}: {detail}")
    if FAILURES:
        print("\n失败明细:")
        for f in FAILURES:
            print("  " + f)
        return 1
    print("全部通过，未发现 500 或未处理异常。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
