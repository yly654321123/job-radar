# -*- coding: utf-8 -*-
"""
国家大学生就业服务平台（24365）公开岗位采集器。

数据来源：https://job.ncss.cn/student/jobs/ （列表接口 + 公开详情页）
采集范围：工科方向岗位（计算机/软件、数据与算法、电子通信硬件、电气自动化、机械结构车辆、材料能源化工）
只取岗位本身的公开信息（名称、公司、城市、薪资、学历、专业、JD 正文），不涉及任何个人信息。

用法：
    python ncss_crawler.py                       # 采集约 50 条工科岗位
    python ncss_crawler.py --max-jobs 24         # 调整总量
    python ncss_crawler.py --no-resume           # 忽略上次结果重新采集
"""
from __future__ import annotations

import argparse
import html
import json
import random
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from datetime import datetime, timezone, timedelta
from pathlib import Path

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")

BASE = "https://job.ncss.cn"
LIST_API = BASE + "/student/jobs/jobslist/ajax/"
DETAIL_URL = BASE + "/student/jobs/{job_id}/detail.html"
UA = ("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
      "(KHTML, like Gecko) Chrome/131.0 Safari/537.36")
LIST_HEADERS = {
    "User-Agent": UA,
    "Referer": BASE + "/student/jobs/index.html",
    "X-Requested-With": "XMLHttpRequest",
    "Accept": "application/json, text/javascript, */*; q=0.01",
}

DEFAULT_OUT = Path(__file__).resolve().parent / "data" / "ncss_engineering_jobs.json"

# 每个方向：检索词、目标条数
CATEGORY_QUERIES = [
    ("计算机与软件", ["Java", "后端", "前端", "测试", "运维", "软件"], 11),
    ("数据与算法", ["算法", "数据"], 5),
    ("电子通信与硬件", ["嵌入式", "硬件", "通信", "芯片"], 10),
    ("电气自动化与机器人", ["电气", "自动化", "机器人", "智能制造", "控制"], 9),
    ("机械结构与车辆", ["机械", "结构", "车辆", "机电"], 9),
    ("材料能源与化工", ["材料", "能源", "化工", "电池", "新能源", "化学"], 6),
]
MAX_PER_COMPANY = 2  # 同一家公司最多保留几条，避免列表被单一公司刷屏

TITLE_MUST = ("工程师", "开发", "研发", "算法", "设计", "测试", "运维", "技术", "嵌入式",
              "硬件", "软件", "芯片", "电气", "自动化", "机械", "结构", "通信", "电子",
              "车辆", "材料", "能源", "数据", "网络", "系统", "前端", "后端", "机器人",
              "工艺", "控制", "仿真", "电路", "半导体", "集成电路", "PLC", "FPGA")
TITLE_BAN = ("销售", "经理", "总监", "管培", "储备", "专员", "技工", "普工", "操作工",
             "维修", "客服", "文员", "财务", "会计", "人事", "行政", "采购", "钳工",
             "装配", "贴装", "学徒", "司机", "保安", "业务", "招商", "主播", "运营",
             "策划", "编辑", "讲师", "教师", "辅导员", "律师", "翻译", "顾问", "外贸",
             "商务", "市场", "产品经理", "项目管理", "实施顾问", "咨询", "培训", "招生",
             "实训", "课程", "教育", "跨境电商", "技师", "技术员", "公告", "高层次人才", "博士后")

# JD 正文出现这些词的直接跳过：招生/招转培类广告，不是真实岗位
JD_BAN = ("招生", "培训费", "实训基地", "就业班", "先就业后付款", "带薪培训期",
          "免费带薪培训", "岗前培训费", "课程顾问", "报名咨询")

PROVINCE_NAMES = [
    "北京市", "天津市", "上海市", "重庆市", "内蒙古自治区", "广西壮族自治区", "西藏自治区",
    "宁夏回族自治区", "新疆维吾尔自治区", "河北省", "山西省", "辽宁省", "吉林省", "黑龙江省",
    "江苏省", "浙江省", "安徽省", "福建省", "江西省", "山东省", "河南省", "湖北省", "湖南省",
    "广东省", "海南省", "四川省", "贵州省", "云南省", "陕西省", "甘肃省", "青海省", "台湾省",
]

TZ = timezone(timedelta(hours=8))


def log(msg: str) -> None:
    print(msg, flush=True)


def http_get(url: str, headers: dict, timeout: int = 15, retries: int = 3) -> bytes | None:
    """礼貌抓取：失败退避重试，不做任何验证码/反爬绕过。"""
    for attempt in range(retries):
        try:
            req = urllib.request.Request(url, headers=headers)
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                return resp.read()
        except (urllib.error.URLError, TimeoutError, OSError) as e:
            wait = 1.5 * (attempt + 1)
            log(f"  [warn] 请求失败({attempt + 1}/{retries}) {url} -> {e}，{wait:.1f}s 后重试")
            time.sleep(wait)
    return None


def search(keyword: str, offset: int = 1, limit: int = 20) -> list[dict]:
    url = LIST_API + "?" + urllib.parse.urlencode({"jobName": keyword, "offset": offset, "limit": limit})
    raw = http_get(url, LIST_HEADERS)
    if not raw:
        return []
    try:
        data = json.loads(raw.decode("utf-8"))
    except json.JSONDecodeError:
        return []
    rows = (data.get("data") or {}).get("list") or []
    out = []
    for row in rows:
        row["_keyword"] = keyword
        out.append(row)
    return out


def classify(title: str) -> str | None:
    """按岗位名称归到工科方向；顺序即优先级。"""
    t = title or ""
    if any(k in t for k in ("算法", "数据", "人工智能", "机器学习", "大模型", "视觉", "推荐")):
        return "数据与算法"
    if any(k in t for k in ("嵌入式", "硬件", "通信", "芯片", "电子", "射频", "电路", "半导体", "集成电路", "FPGA", "PCB")):
        return "电子通信与硬件"
    if any(k in t for k in ("电气", "自动化", "机器人", "控制", "PLC", "智能制造")):
        return "电气自动化与机器人"
    if any(k in t for k in ("机械", "结构", "车辆", "工艺", "仿真", "模具", "热能", "动力")):
        return "机械结构与车辆"
    if any(k in t for k in ("材料", "能源", "化工", "化学", "电池", "新能源", "光伏", "储能", "冶金")):
        return "材料能源与化工"
    if any(k in t for k in ("Java", "后端", "前端", "软件", "测试", "运维", "开发", "计算机", "网络", "系统", "全栈")):
        return "计算机与软件"
    return None


def is_relevant(title: str) -> bool:
    t = title or ""
    if any(bad in t for bad in TITLE_BAN):
        return False
    return any(k in t for k in TITLE_MUST)


def strip_tags(fragment: str) -> str:
    # 先反转义再清标签：个别 JD 正文里带 &lt;p&gt; 这类转义后的富文本
    s = html.unescape(fragment)
    s = re.sub(r"(?is)<(script|style)[^>]*>.*?</\1>", "", s)
    s = re.sub(r"(?i)<br\s*/?>", "\n", s)
    s = re.sub(r"(?i)</(p|div|li|h\d|tr|ol|ul|table|section)>", "\n", s)
    s = re.sub(r"<[^>]+>", "", s)
    s = re.sub(r"<[^>]*>", "", html.unescape(s))
    lines = [re.sub(r"[ \t\u3000\xa0]+", " ", ln).strip() for ln in s.splitlines()]
    return "\n".join(ln for ln in lines if ln)


def pick(pattern: str, text: str, group: int = 1, flags: int = re.S) -> str:
    m = re.search(pattern, text, flags)
    return html.unescape(re.sub(r"<[^>]+>", "", m.group(group))).strip() if m else ""


def short_province(province: str) -> str:
    p = (province or "").strip()
    for suffix in ("维吾尔自治区", "壮族自治区", "回族自治区", "自治区", "省", "市"):
        if p.endswith(suffix):
            return p[: -len(suffix)]
    return p


def normalize_city(text: str, province: str = "") -> str:
    """把 "湖南省长沙市" 归一成 "长沙"、"北京市海淀区" 归一成 "北京"。"""
    raw = (text or "").strip()
    prov_short = short_province(province)
    if raw in ("", "全国", "--", "-", "不限"):
        return prov_short or "不限"
    t, prov = raw, ""
    for p in sorted(PROVINCE_NAMES, key=len, reverse=True):
        if raw.startswith(p):
            t, prov = raw[len(p):].strip(), p
            break
    if prov.endswith("市"):                       # 直辖市：北京/上海/天津/重庆
        return prov[:-1]
    if not prov and prov_short in ("北京", "天津", "上海", "重庆"):
        return prov_short
    if re.search(r"(区|县)$", t) and not re.search(r"市$", t):   # 区县一级归到省级
        return prov_short or t
    t = re.sub(r"(市|地区|自治州|盟)$", "", t).strip()
    return t or prov_short or raw


def parse_salary(text: str) -> tuple[int | None, int | None]:
    """详情页薪资形如 "14k-14k" / "8-15K·13薪" / "面议"，换算成 元/月。"""
    s = (text or "").lower().replace(" ", "")
    m = re.search(r"(\d+(?:\.\d+)?)k?-(\d+(?:\.\d+)?)k", s)
    if not m:
        return None, None
    lo, hi = float(m.group(1)), float(m.group(2))
    low_v, high_v = int(round(lo * 1000)), int(round(hi * 1000))
    if low_v <= 0 or high_v <= 0 or low_v > high_v:
        return None, None
    return low_v, high_v


def parse_detail(page: str, item: dict) -> dict | None:
    """从公开详情页提取岗位信息；结构不符时返回 None。"""
    title = pick(r'<li[^>]*id="jobName"[^>]*>(.*?)</li>', page) or item.get("positionName") or ""
    title = title or (item.get("jobName") or "").strip()
    company = pick(r'<span id="realCorpName">(.*?)</span>', page) or (item.get("recName") or "").strip()

    # JD 正文：jobdetail-box 容器；到右侧公司信息块为止
    start = page.find('class="jobdetail-box"')
    if start < 0:
        return None
    start = page.find(">", start) + 1
    ends = [page.find(m, start) for m in ('class="con-right', 'class="share-chart"', 'id="corpName"', 'class="morejob"')]
    ends = [e for e in ends if e > start]
    end = min(ends) if ends else start + 12000
    lt = page.rfind("<", start, end)  # 丢掉被截断的半个标签
    if lt > start:
        end = lt
    jd = strip_tags(page[start:end])
    # 部分岗位附带英文机翻，截掉重复的英文段
    m = re.search(r"\n\s*(Job Responsibilities|Job Description|Responsibilities)\b", jd)
    if m and m.start() > 80:
        jd = jd[:m.start()].strip()

    salary_text = pick(r'<ul class="salary[^"]*">.*?<span>(.*?)</span>', page)
    # 薪资区间也可能出现在 li 文本里，用正则兜底
    low = item.get("lowMonthPay") or 0
    high = item.get("highMonthPay") or 0
    if low and high and 0 < low <= high:
        salary_min, salary_max = int(round(low * 1000)), int(round(high * 1000))
    else:
        salary_min, salary_max = parse_salary(salary_text)

    city_raw = pick(r'<div class="site-tag">(.*?)</div>', page)
    province = (item.get("areaCodeName") or "").strip()
    city = normalize_city(city_raw, province)

    degree = pick(r'<ul class="salary[^"]*">.*?</li>.*?</li>.*?<span>(.*?)</span>', page)
    if degree and ("本科" not in degree and "硕士" not in degree and "大专" not in degree and "博士" not in degree and "学历" not in degree and "不限" not in degree):
        degree = ""
    major = pick(r'<div class="major"[^>]*>(.*?)</div>', page)
    source = pick(r'<span class="source-sp"[^>]*>(.*?)</span>', page)
    industry = pick(r'<span id="mainindustries"[^>]*>(.*?)</span>', page)
    company_type = pick(r'公司性质</span>\s*<span[^>]*>(.*?)</span>', page)
    company_scale = pick(r'公司规模</span>\s*<span[^>]*>(.*?)</span>', page)
    address = pick(r'<span[^>]*id="companyNameMap"[^>]*>(.*?)</span>', page)

    ts = item.get("publishDate")
    publish_date = datetime.fromtimestamp(ts / 1000, TZ).strftime("%Y-%m-%d") if isinstance(ts, (int, float)) and ts else ""

    job_id = item.get("jobId") or ""
    if not job_id:
        return None
    return {
        "job_id": job_id,
        "title": title,
        "company": company,
        "city": city,
        "province": province,
        "salary_min": salary_min,
        "salary_max": salary_max,
        "salary_text": salary_text,
        "degree": degree,
        "major": major,
        "headcount": item.get("headCount") or 0,
        "source": source or item.get("sourcesNameCh") or "",
        "industry": industry,
        "company_type": company_type,
        "company_scale": company_scale,
        "address": address,
        "publish_date": publish_date,
        "source_url": DETAIL_URL.format(job_id=job_id),
        "jd_raw": jd,
    }


def jd_usable(jd: str) -> bool:
    if len(jd) < 100:
        return False
    hints = ("职责", "要求", "任职", "岗位", "负责", "熟悉", "掌握", "专业", "优先")
    return sum(1 for h in hints if h in jd) >= 2


def job_key(rec: dict) -> str:
    return "|".join(((rec.get("company") or "").strip().lower(),
                     (rec.get("title") or "").strip().lower(),
                     (rec.get("city") or "").strip()))


def load_existing(path: Path) -> dict[str, dict]:
    if not path.exists():
        return {}
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except (json.JSONDecodeError, OSError):
        return {}
    return {j["job_id"]: j for j in data.get("jobs", []) if j.get("job_id")}


def save(path: Path, jobs: dict[str, dict]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    payload = {
        "source": "国家大学生就业服务平台（24365）公开岗位",
        "source_home": BASE + "/student/jobs/index.html",
        "note": "仅采集公开岗位信息，不含个人简历/联系方式；仅供课程项目演示使用。",
        "generated_at": datetime.now(TZ).strftime("%Y-%m-%d %H:%M:%S"),
        "count": len(jobs),
        "jobs": list(jobs.values()),
    }
    tmp = path.with_suffix(".tmp")
    tmp.write_text(json.dumps(payload, ensure_ascii=False, indent=1), encoding="utf-8")
    tmp.replace(path)


def crawl(out: Path, max_jobs: int, delay: float, resume: bool) -> None:
    quota = {cat: q for cat, _, q in CATEGORY_QUERIES}
    if max_jobs > 0:
        total = sum(quota.values())
        if max_jobs < total:
            # 按比例缩小各方向目标
            for k in quota:
                quota[k] = max(1, round(quota[k] * max_jobs / total))

    jobs = load_existing(out) if resume else {}
    have: dict[str, int] = {}
    comp_count: dict[str, int] = {}
    keys: set[str] = set()
    for j in jobs.values():
        have[j.get("category")] = have.get(j.get("category"), 0) + 1
        comp_count[j["company"]] = comp_count.get(j["company"], 0) + 1
        keys.add(job_key(j))
    if jobs:
        log(f"已有 {len(jobs)} 条（" + "，".join(f"{k}:{v}" for k, v in have.items()) + "）")
    else:
        log("开始新采集")

    seen_ids = set(jobs.keys())
    pre_keys: set[str] = set()
    queued_comp: dict[str, int] = {}
    candidates: list[tuple[dict, str]] = []
    for cat, keywords, _ in CATEGORY_QUERIES:
        need = quota[cat] - have.get(cat, 0)
        if need <= 0:
            continue
        picked = 0
        for kw in keywords:
            for page_no in (1, 2):
                rows = search(kw, offset=page_no)
                time.sleep(delay * 0.6)
                for row in rows:
                    jid = row.get("jobId")
                    title = (row.get("jobName") or "").strip()
                    comp = (row.get("recName") or "").strip()
                    if not jid or jid in seen_ids or not is_relevant(title) or classify(title) != cat:
                        continue
                    pk = comp.lower() + "|" + title.lower()
                    if pk in pre_keys:
                        continue
                    if comp_count.get(comp, 0) + queued_comp.get(comp, 0) >= MAX_PER_COMPANY:
                        continue
                    pre_keys.add(pk)
                    queued_comp[comp] = queued_comp.get(comp, 0) + 1
                    candidates.append((row, cat))
                    picked += 1
                    if picked >= need * 4:
                        break
                if picked >= need * 4 or len(rows) < 20:
                    break
            if picked >= need * 4:
                break

    log(f"候选岗位 {len(candidates)} 条，开始抓取详情……")
    fetched = 0
    for row, cat in candidates:
        if quota[cat] - have.get(cat, 0) <= 0:
            continue
        jid = row["jobId"]
        comp = (row.get("recName") or "").strip()
        if comp_count.get(comp, 0) >= MAX_PER_COMPANY:
            continue
        page_raw = http_get(DETAIL_URL.format(job_id=jid), {"User-Agent": UA, "Referer": BASE + "/student/jobs/index.html"})
        time.sleep(delay + random.uniform(0, 0.4))
        if not page_raw:
            continue
        page = page_raw.decode("utf-8", errors="ignore")
        rec = parse_detail(page, row)
        if not rec or not jd_usable(rec["jd_raw"]):
            continue
        if any(bad in rec["jd_raw"] for bad in JD_BAN) or any(bad in rec["title"] for bad in TITLE_BAN):
            continue
        key = job_key(rec)
        if key in keys:
            continue
        if len(rec["jd_raw"]) > 28000:
            rec["jd_raw"] = rec["jd_raw"][:28000]
        rec["category"] = cat
        rec["fetched_at"] = datetime.now(TZ).strftime("%Y-%m-%d %H:%M:%S")
        jobs[jid] = rec
        keys.add(key)
        comp_count[rec["company"]] = comp_count.get(rec["company"], 0) + 1
        have[cat] = have.get(cat, 0) + 1
        fetched += 1
        log(f"  [{have[cat]}/{quota[cat]}] {cat} | {rec['title']} | {rec['company']} | {rec['city']} | JD {len(rec['jd_raw'])} 字")
        if fetched % 5 == 0:
            save(out, jobs)

    save(out, jobs)
    log(f"完成：本次新增 {fetched} 条，共 {len(jobs)} 条 -> {out}")


def main() -> None:
    ap = argparse.ArgumentParser(description="国家大学生就业服务平台公开岗位采集（工科方向）")
    ap.add_argument("--out", type=Path, default=DEFAULT_OUT)
    ap.add_argument("--max-jobs", type=int, default=50, help="总条数上限，<=0 表示按各方向配额")
    ap.add_argument("--delay", type=float, default=0.8, help="请求间隔基数（秒）")
    ap.add_argument("--no-resume", action="store_true", help="忽略已有结果文件，重新采集")
    args = ap.parse_args()
    crawl(args.out, args.max_jobs, max(0.3, args.delay), resume=not args.no_resume)


if __name__ == "__main__":
    main()
