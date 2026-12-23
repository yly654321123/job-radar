# 岗位雷达 · 开发日志

> 用途：记录每天真实发生的开发动作，配合 Git 提交时间线供验收核验。
> 规则：只写当天真实做过的事，不补写、不伪造。每条对应一次 `git commit`。

---

## 2026-12-20（第 1 天）

**项目状态**：完成初始版本（Spring Boot 后端 + Vue 3 前端 + 13 张表 + 双引擎匹配），代码说明文档与截图齐备。

**今日实际工作**
- 核定选题方向与作业要求的契合度，确认匹配解释作为核心亮点
- 制定每日开发记录规范，明确 commit message 格式与红线
- 配置本仓库提交身份（杨路遥 / 241411040180@student.local）
- 建立本开发日志，作为后续每日记录的载体

**已知问题（需后续处理）**
- 初始 4 个 commit 集中在同一时间，不符合"分阶段提交"要求；不伪造时间，从今天起靠真实增量提交逐步摊开演进记录

**今日 commit**
- docs: 建立开发日志与每日记录规范

**明日计划**
- 第 1 周地基复查：核对建表 SQL 与 Entity 一致性，补一条真实改进并提交

---

## 2026-12-21（第 2 天）

**今日实际工作**
- 通读并自查匹配、简历、投递、工作台、资料设置各模块，对照接口与前端表单逐个验证边界情况
- 修复个人资料保存：改为按字段更新（未传字段保持原值）；期望薪资改用字符串传参，区分「不传 / 清空 / 修改」
- 修复简历另存新版本：版本号改为取当前最大版本 +1，新版本不再复制默认标记（避免出现多份默认简历）
- 修复投递记录编辑：`updateEditable` 补上 `closed_reason`，结束原因可以正确持久化
- 修复工作台待面试统计：只统计结果待定且时间未到的场次，数量在截断为 4 条之前计算
- 岗位创建/更新补充后端薪资校验（非负、下限不高于上限）
- 多表写操作补充 `@Transactional`：岗位创建/重新解析/保存要求、投递阶段流转与添加面试、简历新建/上传/另存/设为默认/删除、面试题生成
- 清理 `MatchService` 中未使用的预留空方法
- 新增 6 个测试类、共 19 个单元测试（规则引擎、证据回验与计分、投递状态机、资料局部更新、简历版本、工作台统计）

**遇到的问题 & 解决**
- 问题：资料页整表单提交时，薪资传 `null` 既可能是「没填」也可能是「清空」，后端无法区分
- 解决：薪资字段改为字符串传参——不传（`null`）保持原值，空串清空，数字字符串更新
- 问题：离线 Maven 缺少 surefire 的 JUnit Platform 运行器，`mvn -o test` 无法执行
- 解决：联网执行一次 `mvn test` 拉取 `surefire-junit-platform` 后，测试可正常运行

**验证结果**
- `mvn test`：19 个用例全部通过
- `npm run build`：前端构建通过
- 重启后端后 `/api/health` 返回 `UP`

**今日 commit**
- fix(profile): 个人资料按字段局部更新，期望薪资支持清空
- fix(resume): 另存版本统一递增版本号，并补齐写操作事务
- fix(application): 编辑投递时持久化结束原因，补充流转事务
- fix(dashboard): 工作台待面试只统计未完成且未开始的场次
- fix(job): 创建岗位补充薪资范围校验并为写操作加事务
- fix(question): 生成面试题时保证删除与重建的原子性
- refactor(match): 移除未使用的预留空方法
- test: 补充规则引擎与服务层单元测试
- docs: 补充 12-21 开发日志

**明日计划**
- 检查前端构建 chunk 过大的警告，尝试路由懒加载或分包
- 继续核查洞察页统计（漏斗、趋势、技能缺口）在空数据与边界数据下的表现

---

## 2026-12-22（第 3 天）

**今日实际工作**
- 验证 BOSS 直聘等站点的可抓取性：未登录搜索页只返回校验页，且协议禁止抓取，放弃直采、不写绕过反爬的代码
- 改用国家大学生就业服务平台（24365）公开岗位接口与详情页，编写采集脚本 `tools/crawler/ncss_crawler.py`
  - 覆盖 6 个工科方向（计算机与软件、数据与算法、电子通信与硬件、电气自动化与机器人、机械结构与车辆、材料能源与化工）
  - 标题词根过滤 + 招生/培训广告过滤 + 同公司最多 2 条 + 两级去重 + 请求间隔 0.8s 与随机抖动
  - 字段清洗：城市归一、薪资换算为元/月、截掉英文机翻段、清理转义 HTML 残留
  - 采集 49 条真实岗位写入 `tools/crawler/data/ncss_engineering_jobs.json`（覆盖 24 个城市，JD 平均 295 字）
- 编写导入脚本 `tools/crawler/import_to_jobradar.py`：登录 → 按来源链接去重 → 创建岗位并自动解析 JD → 触发规则匹配；支持 `--dry-run`、`--limit`、`--category`、`--no-analyze`、`--refresh`
- 导入演示账号 49 条真实岗位并全部匹配成功（解析要求 2~16 条、平均 8.3 条；匹配分 21.4~86.2、平均 58.8）
- 真实数据暴露出 4 个规则引擎问题并修复（`RuleEngine`）：
  1. 单行 JD 的「1、2.」「（3）」编号不切分，整段被当成一条要求，1 条软要求就能拿 100 分 → 解析前按编号换行
  2. 学历要求只看简历里有没有「本科/硕士」字样，要求硕士、简历本科也判 MATCH → 按学历层次比较（博士>硕士>本科>大专），不足判 GAP 并给出提示
  3. 非技能类要求的证据句用 `firstHit` 取第一个命中的词，结果引用到「小明同学 | Java 后端开发实习生」抬头行 → 改为从正文经历句里取证据，跳过抬头/求职意向行
  4. 「专业基础知识扎实」因含「专业」被归为学历要求 → 收紧专业类关键词匹配
- 规则调整后把缓存版本 `ai.prompt-version` 从 v1 升到 v2、维度里规则版本标注为 `scoring-v2`，保证旧缓存失效
- 补充 4 个单元测试（学历层次比较、单行编号切分、证据跳过抬头行、专业基础不误判），规则引擎测试增至 8 个
- 晚间对真实数据再做一轮复查，又修了 4 处：
  - `RuleEngine` 学历要求增加专业方向粗核对：学历达标但专业明显不对口（电气岗要求电气/自动化/机电，简历是计算机）降为 PARTIAL 并写明原因；专业不限或识别不出专业时不做惩罚，避免误伤
  - `SkillNormalizer.evidenceFor` 跳过「姓名 | 求职意向」这类抬头行，技能类证据引用落到项目/实习句
  - `DashboardService.insights` 将「技能缺口 Top」里过长的整段要求缩成短标签（如「自动化测试程序开发」），完整内容放进 `detail` 供图表悬浮显示
  - 前端：工作台漏斗说明改写为「演示账号初始记录为系统预置样例」；窄屏登录页隐藏简介与步骤、压缩间距，避免密码框被挤到首屏外
  - 规则调整后 `prompt-version` 升到 v3、规则版本标 `scoring-v3`，重算 49 条岗位

**遇到的问题 & 解决**
- 问题：`--refresh` 调 `/api/jobs/{id}/reparse` 全部返回 500
- 解决：核对 Controller 后确认接口路径是 `/api/jobs/{id}/parse`，修正脚本后 49 条全部刷新成功
- 问题：重跑刷新后匹配分数、证据文本没有变化
- 解决：`MatchService` 的缓存键含 `promptVersion`，规则改了但版本号没变，命中旧缓存；升级 `prompt-version` 后重新分析生效
- 问题：首次采集混入同一岗位多条重复、同一公司刷屏、招生培训广告与人才招聘公告
- 解决：标题黑名单 + 正文广告词过滤 + 同公司上限 2 条 + 「公司+岗位名+城市」去重

**验证结果**
- `mvn -o test`：26 个用例全部通过（规则引擎 10 个，含专业对口与技能证据 2 个新用例；工作台/洞察 2 个）
- 重启后端（8080，`/api/health` 返回 `UP`）后重跑 `--refresh`，49 条真实岗位全部分析成功
- 修复前 3 条岗位虚高 100 分，修复后最高 86.2 分、无一异常满分
- 复查后分数区间 21.4~86.2、平均 57.8；电气设备调试岗（专业不对口）从 85.0 降到 65.9，缺口榜变为「算法 / 项目管理 / Python / 消息队列 / 性能优化」等短标签
- `npm run build` 通过，前端 5173 正常

**今日 commit**
- feat(tools): 新增工科岗位采集与导入脚本
- chore(data): 补充 49 条真实工科岗位采集样本
- fix(rule): 切分单行 JD 编号、按学历层次比较并修正证据句选取（含 4 个回归用例）
- docs: 补充 12-22 开发日志
- fix(rule): 学历要求增加专业方向核对，技能证据跳过简历抬头行
- fix(dashboard): 数据复盘缺口名称缩短为标签并保留完整说明
- fix(ui): 修正漏斗口径说明并优化窄屏登录页
- docs: 补充 12-22 晚间复查记录

**明日计划**
- 前端岗位库增加「真实数据来源」标识（来源链接已在 `sourceUrl` 中），并处理构建 chunk 过大的警告
- 准备答辩：梳理匹配算法（70/30 计分、证据回验）与投递状态机的讲解要点

---

## 2026-12-23（第 4 天）

**今日实际工作**
- 做了一轮接口级异常输入测试：登录、全量只读接口、非法 ID、非法时间/阶段/轮次、超长字段等 30+ 场景，发现一批 Spring MVC 参数错误被统一吞成 500「服务器开小差了」
- `GlobalExceptionHandler` 补齐 400/404/405 分类处理：参数类型不匹配、请求体 JSON 无法解析、缺少必要参数、请求方式不支持、接口不存在、数据长度截断、非法参数，均返回明确中文提示；只保留真正未知异常为 500 并记日志
- `Requests` 补齐字段长度与轮次范围校验（按建表 SQL 的 VARCHAR 长度：公司/岗位 120、城市 60、来源链接 600、昵称 50、邮箱 100、目标岗位 100、目标城市 60、要求内容 500、面试轮次 1~99、掌握程度非空等）
- 服务层补一道截断兜底：`AuthService` 注册/更新资料、`ResumeService` 简历标题与文件名
- 前端构建优化：Element Plus 改为按需注册实际用到的 6 个组件、ECharts 改为 `echarts/core` + 柱/线图与必需组件、Vite 手动分包；打包从 2 个 >1MB 的块变为最大 496KB，构建警告消失
- 岗位库列表增加真实岗位来源标识（24365 平台 / 含来源链接），详情页已有「查看原 JD」链接
- 新增 7 个单元测试（异常处理映射 3 个、请求参数校验 4 个），后端测试总数 26 → 33

**遇到的问题 & 解决**
- 问题：`GET /api/jobs/abc`、`POST /api/applications/{id}/interviews` 传 `"not-a-date"`、超长公司名等一律返回 500，后端日志出现 7 处 `Unhandled exception`
- 解决：在 `GlobalExceptionHandler` 中按异常类型映射 400/404/405，并在 DTO 中加入 `@Size` / `@Min` 校验；复测后 `Unhandled exception` 为 0，所有非法输入均返回可读的 400 提示
- 问题：前端 `element-plus` 与 `echarts` 打包超过 500KB 告警
- 解决：按需注册组件 + ECharts 核心按需 `use()` + 拆分 vendor chunk；前端构建无告警
- 问题：联调测试产生一条临时面试记录（application 54，2026-12-25 10:00）
- 解决：通过 `DELETE /api/interviews/4` 清理，演示数据恢复为 3 条面试

**验证结果**
- `mvn -o test`：33 个用例全部通过
- `npm run build`：通过且无 chunk 过大警告；`/api/health` 返回 `UP`，前端 5173 正常
- 接口异常输入复测 30+ 场景：0 个 500、0 条 `Unhandled exception`；管理员接口与非管理员 403 均正常
- 浏览器打开工作台确认页面渲染正常

**今日 commit**
- fix(error): 参数与请求格式错误统一映射为 400/404/405，不再误报 500
- fix(validation): 按建表长度补齐请求字段校验与服务层截断兜底
- perf(frontend): Element Plus 与 ECharts 按需引入并拆分打包块
- feat(jobs): 岗位库列表标注真实数据来源
- test: 补充异常处理与请求校验单元测试
- docs: 补充 12-23 开发日志

**明日计划**
- 答辩准备：整理匹配算法（70/30 计分、证据回验、规则降级）与投递状态机的讲解提纲
- 检查 README 与代码说明文档中的版本号、启动命令和截图是否与当前代码一致

---

## 12-23（第 4 天 · 晚间接口回归与上传异常修复）

**今日实际工作**
- 编写 `tools/api_smoke_test.py`：按系统「业务 code + HTTP 状态」双层约定，覆盖注册登录、资料边界、简历版本与 PDF 上传、岗位检索/解析/分析、投递状态机、面试日程、看板统计、鉴权与跨用户数据隔离，共 68 个端到端接口用例
- 修复简历上传缺少 `file` 部分时落入 500 的问题（`GlobalExceptionHandler` 新增 `MissingServletRequestPartException`、`MultipartException` 映射）
- 为 `AuthController.profile` 补 `@Valid`，使已定义的 `@Size` 校验真正生效，避免超长昵称被静默截断而前端无提示
- 补充 `GlobalExceptionHandlerTest` 上传异常用例，后端单元测试增至 34 个

**遇到的问题 & 解决**
- 问题：POST `/api/resumes/upload`  multipart 中不带 `file` 字段时抛出 `MissingServletRequestPartException`，进入兜底异常处理返回 500，日志记录 `Unhandled exception`
- 解决：在 `GlobalExceptionHandler` 中单独映射为 400「缺少上传文件：file」，并一并处理畸形 multipart 请求；复测 0 个 500、0 条 `Unhandled exception`
- 问题：DTO 中已为 `Requests.Profile` 声明 `@Size(max=50)`，但控制器漏写 `@Valid`，导致昵称传 60 字符时返回成功并静默截断
- 解决：补 `@Valid`，与其余接口的字段校验口径保持一致
- 问题：测试脚本最初用 HTTP 状态码判断业务错误，与本项目 `Result.code` 约定不符
- 解决：脚本改为同时校验 HTTP 状态与业务 code，并补充跨用户隔离、合法 PDF 上传等 13 个场景

**验证结果**
- `mvn -o test`：34 个用例全部通过
- `python tools/api_smoke_test.py`：68 个接口用例全部通过，0 个 500、0 条未处理异常
- `npm run build`：通过，无 chunk 过大警告；前端 5173 与 `/api` 代理健康检查正常
- 后端日志 `Unhandled exception` 计数：0

**今日 commit**
- fix(error): 简历上传缺少文件或表单格式异常统一返回 400
- fix(validation): 个人资料接口启用 @Valid 使字段长度校验生效
- test: 补充上传异常单元测试及 68 项端到端接口回归脚本

**明日计划**
- 答辩准备：整理匹配算法（70/30 计分、证据回验、规则降级）与投递状态机的讲解提纲
- 检查 README 与代码说明文档中的版本号、启动命令和截图是否与当前代码一致

---

## 12-23（第 4 天 · 午间业务深度回归与 JD 噪声过滤）

**今日实际工作**
- 新增 `tools/api_business_test.py`：从 24365 真实岗位快照抽 5 条 JD 跑完整解析→匹配→证据回验→缓存链路，并覆盖状态机全生命周期、面试准备题、PDF 上传边界、Emoji 输入与检索过滤，共 179 项业务断言
- 修复 `RuleEngine.parseJob` 对带【】栏目名及工作地点/投递邮箱等噪声行的误判，避免「【工作地点】」「广东惠州」「hr@xxx.com」被当成岗位能力要求并生成无意义缺口建议
- 补充 `RuleEngineTest` 栏目噪声过滤用例，后端单元测试增至 35 个

**遇到的问题 & 解决**
- 问题：真实 JD 中 `【岗位职责】`、`【工作地点】`、`广东惠州`、`【投递路径1】邮箱：...` 被解析成岗位要求，导致匹配明细出现「建议对照要求『广东惠州』补充更直接的项目证据」这类无效提示
- 解决：在 `parseJob` 中识别【】栏目行与纯栏目行，对工作地点/投递路径/联系方式等元信息栏目只跳过紧邻的一行取值，并过滤邮箱、网申链接噪声；保留 `【专业要求】` 后的真实专业要求
- 问题：测试脚本断言 PARTIAL 项不应有 gapAdvice，但 PARTIAL 的设计本就带改进建议，且面试题生成需先完成一次匹配分析
- 解决：断言细化为 MATCH 无建议、PARTIAL/GAP 有建议；面试题测试前先触发分析并等待完成

**验证结果**
- `mvn -o test`：35 个用例全部通过
- `python tools/api_business_test.py`：179 项业务断言全部通过
- `python tools/api_smoke_test.py`：68 个接口用例全部通过，0 个 500、0 条 `Unhandled exception`
- 浏览器打开前端登录页确认渲染正常，后端 `/api/health` 为 `UP`

**今日 commit**
- fix(rule): JD 解析跳过栏目名、工作地点与投递邮箱等非能力要求行
- test(rule): 补充栏目噪声过滤单元测试
- test: 补充 179 项业务逻辑深度回归脚本

**明日计划**
- 答辩准备：整理匹配算法（70/30 计分、证据回验、规则降级）与投递状态机的讲解提纲
- 检查 README 与代码说明文档中的版本号、启动命令和截图是否与当前代码一致

---

## 12-23（第 4 天 · 并发与接口契约回归）

**今日实际工作**
- 新增 `tools/api_integrity_test.py`：静态比对前端 `api/index.js` 39 个端点与后端控制器映射，并测试分析缓存失效、并发分析去重、并发状态流转、简历版本单调性与下一步提醒清除，共 13 项断言
- 修复 `MatchService.start` 并发重复建分析任务的问题（方法加 `synchronized`）
- 修复 `ApplicationService.changeStage` 并发重复推进写入重复事件的问题（新增 `updateStageIfCurrent` 乐观条件更新）
- 补充 `ApplicationServiceTest` 并发冲突用例，后端单元测试增至 36 个

**遇到的问题 & 解决**
- 问题：5 个并发 `POST /api/jobs/{id}/analyze` 请求同时通过 `findProcessing` 检查，创建了 4 个重复分析任务；3 个并发推进同一投递阶段全部成功并写入 3 条重复事件
- 解决：分析启动入口加 `synchronized` 串行化；阶段流转改为 `WHERE id=? AND stage=#{expectedStage}` 条件更新，影响行数不为 1 时拒绝并提示刷新，避免重复事件
- 问题：契约审计脚本未匹配无参数的 `@GetMapping` 等注解，产生 5 个假阳性
- 解决：正则改为支持可选括号参数，并修正前端端点数量阈值

**验证结果**
- `mvn -o test`：36 个用例全部通过
- `python tools/api_integrity_test.py`：13/13 通过（并发分析去重为 1 个任务、并发流转只写 1 条事件）
- `python tools/api_smoke_test.py`：68/68；`python tools/api_business_test.py`：179/179；后端日志 `Unhandled exception` 为 0

**今日 commit**
- fix(concurrency): 分析任务与投递阶段流转增加并发去重保护
- test: 补充并发冲突单元测试与接口契约/一致性回归脚本
- docs: 补充 12-23 并发回归记录

**明日计划**
- 答辩准备：整理匹配算法（70/30 计分、证据回验、规则降级）与投递状态机的讲解提纲
- 检查 README 与代码说明文档中的版本号、启动命令和截图是否与当前代码一致

---

## 12-23（第 4 天 · 边界与异常路径全面排查）

**今日实际工作**
- 新增 `tools/api_edge_test.py`：覆盖新账号空态、注册登录与 JWT 篡改、简历边界/默认简历删除、JD 检索通配符、岗位级联删除、投递与面试边界、HTTP 内容类型错误、特殊字符与 Emoji，共 99 项检查
- 修复不支持的 Content-Type 返回 500 的问题（`GlobalExceptionHandler` 新增 `HttpMediaTypeNotSupportedException` → 415）
- 修复岗位/技能模糊检索中 `%`、`_` 被当作通配符导致「搜 % 命中全部」的问题（新增 `SqlLike.escape` + SQL `escape '!'`）
- 新增 `SqlLikeTest`、`GlobalExceptionHandlerTest` 媒体类型用例，后端单元测试增至 39 个

**遇到的问题 & 解决**
- 问题：向 JSON 接口发 `text/plain` 或无 Content-Type 请求时抛 `HttpMediaTypeNotSupportedException`，落入兜底返回 500 并记录 `Unhandled exception`
- 解决：`GlobalExceptionHandler` 单独映射为 415「请求内容类型不支持，请使用 application/json 提交」；缺 body 等情况仍由 `HttpMessageNotReadableException` 返回 400
- 问题：`GET /api/jobs?q=%` 与 `q=_` 返回全部岗位，搜索条件被 SQL LIKE 当成通配符
- 解决：新增 `SqlLike.escape` 转义 `!`、`%`、`_`，岗位与技能检索 SQL 增加 `escape '!'`，复测搜索 `%`/`_`/`\` 均返回 0 条，普通关键词结论不变

**验证结果**
- `mvn -o test`：39 个用例全部通过
- `python tools/api_edge_test.py`：99/99 通过
- `python tools/api_smoke_test.py`：68/68；`python tools/api_business_test.py`：179/179；`python tools/api_integrity_test.py`：13/13
- 后端日志 `Unhandled exception` 为 0；前端无 `v-html`，特殊字符原样存储由模板转义，无 XSS 注入点

**今日 commit**
- fix(error): 不支持的请求内容类型统一返回 415
- fix(search): 转义 LIKE 通配符，避免百分号/下划线检索命中全部
- test: 补充 SqlLike 转义与 99 项边界异常路径检查脚本
- docs: 补充 12-23 边界排查记录

**明日计划**
- 答辩准备：整理匹配算法（70/30 计分、证据回验、规则降级）与投递状态机的讲解提纲
- 检查 README 与代码说明文档中的版本号、启动命令和截图是否与当前代码一致

---

## 12-23（第 4 天 · 功能收敛：移除管理端与管理员账号）

**今日实际工作**
- 重新审视演示范围：管理端（技能词典维护、AI 调用日志）与管理员账号属于低频辅助功能，答辩演示用不上，反而分散讲解重点、增加文档与测试维护面，决定整体移除
- 前端：删除 `AdminView.vue`、路由 `/admin` 与管理员守卫、侧栏管理端入口、`isAdmin`、`adminApi`，设置页去掉账号角色与管理入口
- 后端：删除 `AdminController`，移除 `SkillMapper`/`AiLogMapper` 仅供管理端使用的查询与增删改方法、`Requests.SkillInput`；用户表与 JWT 去掉 `role` 字段，`JwtUtil`/`UserContext`/`AuthService`/`UserMapper`/`DemoDataInitializer` 同步简化
- 数据库：`database/schema.sql` 去掉 `sys_user.role`；本地库删除旧 `admin` 记录并 `DROP COLUMN role`
- 文档：README 与 `docs/代码说明文档.md` 去掉管理端章节、管理员账号、`/api/admin` 接口与 `10-admin.png` 截图

**遇到的问题 & 解决**
- 问题：管理端入口只有管理员账号可见，演示时反而不容易讲清，且管理端接口需要单独的角色分支，增加理解成本
- 解决：彻底收敛为单角色用户体系，保留核心的岗位解析、证据化匹配、投递看板与复盘；管理员账号不再写入，登录返回「用户名或密码错误」

**验证结果**
- `mvn -o test`：全部通过
- `npm run build`：构建通过，无警告
- 四套接口回归：`api_smoke_test.py` 67/67、`api_edge_test.py` 96/96、`api_business_test.py` 179/179、`api_integrity_test.py` 13/13
- `admin / admin123` 登录失败；`demo / demo123` 正常登录，返回字段不再含 `role`
- 后端日志 `Unhandled exception` 为 0

**今日 commit**
- refactor(scope): 移除管理端页面、接口与管理员角色
- test: 同步移除管理端相关回归用例
- docs: 补充 12-23 功能收敛记录

**明日计划**
- 答辩准备：整理匹配算法（70/30 计分、证据回验、规则降级）与投递状态机的讲解提纲
- 检查 README 与代码说明文档中的版本号、启动命令和截图是否与当前代码一致

---

## 模板（每天复制这一段填写）

```
## YYYY-MM-DD（第 X 天）

**今日实际工作**
- 做了什么（对应哪个模块、哪个 commit）

**遇到的问题 & 解决**
- 问题：xxx
- 解决：xxx（或"待解决，明日处理"）

**今日 commit**
- 类型(模块): 做了什么

**明日计划**
- 做 xxx
```
