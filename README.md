# 岗位雷达（Job Radar）· 求职投递追踪与证据化匹配分析系统

《智能系统开发》期末大作业 · **轨道 B（AI 辅助开发）**

面向大学生求职场景：把招聘 JD 拆成可对照的要求清单，把简历每一段经历对上原文证据，再把「岗位 → 匹配 → 投递 → 面试 → 复盘」串成一条完整的工作流。

![工作台](docs/screenshots/02-workbench.png)

---

## 一、功能一览

| 模块 | 说明 |
| --- | --- |
| 登录注册 | JWT 鉴权、BCrypt 密码哈希；演示账号 `demo / demo123` |
| 岗位库 | 录入 / 编辑 / 删除岗位，粘贴 JD 后自动解析成硬性要求与加分项，可手动校对权重与分类 |
| 证据化匹配 | 调用 AI（可选）或本地规则引擎给出判定与证据句，**后端确定性计分**并回验证据；结果缓存、历史留存、异步轮询 |
| 简历库 | 粘贴文本或上传 PDF（PDFBox 提取），解析技能与摘要，可编辑并另存为新版本，设置默认简历 |
| 投递看板 | 五阶段漏斗 + 已结束列，拖拽推进阶段，抽屉内设置下一步计划、切换简历、记录面试、查看不可篡改的推进历程 |
| 面试日程 | 待参加 / 待补结果 / 已结束分组，快速记录通过或未通过，支持改期、补备注、删除 |
| 面试准备 | 按缺口、技能、项目、行为四类生成针对性面试题，可标记掌握程度、填写答题提纲 |
| 数据复盘 | 推进漏斗、近 14 天动态、技能缺口 Top、匹配分分布、当前阶段分布（ECharts） |
| 设置 | 个人资料与求职目标、期望薪资、账号信息、分析引擎说明 |

## 二、技术栈

- 后端：Java 21、Spring Boot 3.3.5、Spring MVC、MyBatis 3.0.4（XML 映射）、MySQL 8+（开发环境 MySQL 9.5）、JJWT 0.12.6、spring-security-crypto（BCrypt）、PDFBox 3.0.3、Lombok
- 前端：Vue 3.5（`<script setup>`）、Vue Router 4、Pinia 2、Element Plus 2.9（中文语言包 + CSS 变量覆盖）、ECharts 5、vuedraggable 4、lucide-vue-next、Axios、Vite 6
- 数据库：MySQL，库名 `job_radar`，共 13 张表

## 三、目录结构

```
job-radar/
├── backend/                     # Spring Boot 后端（端口 8080）
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/jobradar/
│       │   ├── JobRadarApplication.java
│       │   ├── common/          # Result、BizException、JWT、拦截器、全局异常、SHA-256
│       │   ├── config/          # WebConfig、AsyncConfig、DemoDataInitializer
│       │   ├── controller/      # Auth / Resume / Job / Analysis / Application / Dashboard ...
│       │   ├── dto/Requests.java
│       │   ├── mapper/          # MyBatis Mapper 接口
│       │   ├── model/           # 实体与聚合展示字段
│       │   └── service/         # RuleEngine、AiService、AnalysisWorker、各业务 Service
│       └── resources/
│           ├── application.yml
│           └── mapper/          # JobMapper.xml、ApplicationMapper.xml、StatsMapper.xml
├── frontend/                    # Vue 3 前端（开发端口 5173，/api 代理到 8080）
│   ├── package.json
│   ├── vite.config.js
│   └── src/
│       ├── api/                 # axios 实例与接口封装
│       ├── components/          # QuestionPanel
│       ├── layouts/AppLayout.vue
│       ├── router/index.js
│       ├── stores/auth.js
│       ├── styles.css           # 设计系统与 Element Plus 变量覆盖
│       ├── utils/format.js
│       └── views/               # 登录、工作台、岗位库、岗位详情、简历库、看板、面试、复盘、设置
├── database/
│   ├── schema.sql               # 建库 + 13 张表
│   └── data.sql                 # 38 条标准技能词典
├── docs/
│   ├── 代码说明文档.docx          # 课程提交用说明文档（六部分）
│   ├── 代码说明文档.md            # 同一文档的 Markdown 源稿
│   └── screenshots/             # 运行截图（由真实系统截取）
├── tools/
│   ├── api_*_test.py            # 五套端到端回归测试脚本
│   └── crawler/                 # 24365 公开岗位采集脚本与 49 条真实工科岗位数据
├── .gitignore
├── DEV_LOG.md                   # 逐日开发记录
├── LICENSE
└── README.md
```

## 四、快速开始

### 0. 环境要求

- JDK 21、Maven 3.9+
- Node.js 18+（推荐 20 或 22）、npm 9+
- MySQL 8.0+（本项目在 MySQL 9.5 上验证），默认连接 `localhost:3306`，账号 `root / root`

### 1. 初始化数据库

```bash
# 在项目根目录执行；会创建 job_radar 库、13 张表并导入 38 条技能词典
mysql -uroot -proot < database/schema.sql
mysql -uroot -proot job_radar < database/data.sql
```

> 若你的 MySQL 账号密码不是 `root / root`，可通过环境变量 `DB_USERNAME`、`DB_PASSWORD` 覆盖，或直接修改 `backend/src/main/resources/application.yml`。

### 2. 启动后端

```bash
cd backend
mvn spring-boot:run
```

- 启动地址：`http://localhost:8080`
- 健康检查：`GET http://localhost:8080/api/health`
- **首次启动**会自动执行 `DemoDataInitializer`：当库中不存在 `demo` 用户时，写入演示账号、5 个示例岗位、1 份简历、投递与面试记录，并用本地规则引擎完成 5 次匹配分析（不消耗任何 AI 额度）。

### 3. 启动前端

```bash
cd frontend
npm install
npm run dev
```

- 打开 `http://localhost:5173`
- 开发服务器已配置代理：`/api` → `http://localhost:8080`
- 生产构建：`npm run build`（产物位于 `frontend/dist`）

### 4. 演示账号

| 角色 | 用户名 | 密码 | 说明 |
| --- | --- | --- | --- |
| 普通用户 | `demo` | `demo123` | 内置完整演示数据，登录页可一键填入 |

## 五、配置说明

### 后端 `application.yml` 关键配置

| 配置项 | 环境变量 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `spring.datasource.username` | `DB_USERNAME` | `root` | 数据库账号 |
| `spring.datasource.password` | `DB_PASSWORD` | `root` | 数据库密码 |
| `app.jwt.secret` | `JWT_SECRET` | 本地开发默认值 | JWT 签名密钥，生产环境务必修改 |
| `app.upload-dir` | `UPLOAD_DIR` | `./uploads` | 上传 PDF 的保存目录 |
| `ai.enabled` | `AI_ENABLED` | `false` | 是否启用 AI 语义分析；**默认关闭，使用本地规则引擎** |
| `ai.base-url` | `AI_BASE_URL` | `https://api.deepseek.com` | OpenAI 兼容接口地址 |
| `ai.api-key` | `AI_API_KEY` | 空 | 大模型 API Key |
| `ai.model` | `AI_MODEL` | `deepseek-chat` | 模型名称 |

### 启用 AI（可选）

```bash
# Windows PowerShell 示例
$env:AI_ENABLED="true"; $env:AI_API_KEY="sk-xxxx"; mvn spring-boot:run
```

- AI 负责「判定 + 证据句」，分数始终由后端按权重计算；送 AI 前会对手机号、邮箱、身份证号做掩码。
- AI 调用超时、返回异常或证据句无法在简历原文中定位时，系统自动降级到本地规则引擎或降级该条判定，并记录到 `ai_call_log`。
- 未配置 AI 时，所有解析、匹配、出题均由本地规则引擎完成，功能完整可用。

## 六、核心设计速览

1. **证据化匹配与确定性计分**：硬性要求占 70%、加分项占 30%；`MATCH=1`、`PARTIAL=0.5`、`GAP=0`，按权重归一后乘以维度占比再相加。AI 给出的每条证据句必须能在简历原文中定位（忽略空白与大小写），否则该条判定降级后重新计分，杜绝「无证据高分」。
2. **双引擎与降级**：`AiService`（OpenAI 兼容 `/chat/completions`）与 `RuleEngine`（技能词典 + 关键词规则）产出同构的判定结构；`AnalysisWorker` 统一落库、计分和回验。
3. **缓存与复用**：匹配结果按 `(jobId, resumeId, jdHash, resumeHash, promptVersion)` 缓存，条件未变直接复用；分析在线程池 `aiExecutor` 中异步执行，前端轮询状态。
4. **投递状态机**：`TO_APPLY → APPLIED → WRITTEN_TEST → INTERVIEW → OFFER`，可向前推进或跨阶段推进；进行中可转入 `REJECTED / WITHDRAWN`；已结束可重新回到 `TO_APPLY`。每次变更追加写入 `application_event`，不提供修改与删除接口。添加面试时若阶段早于「面试」会自动推进。
5. **数据隔离**：所有业务查询都带当前登录用户 `userId`，越权访问返回 404。

## 七、文档与截图

- 完整说明文档（六部分）：[`docs/代码说明文档.docx`](docs/代码说明文档.docx) / [`docs/代码说明文档.md`](docs/代码说明文档.md)
- 运行截图目录：`docs/screenshots/`（登录、工作台、岗位库、匹配报告、简历库、投递看板、面试日程、数据复盘、设置）

## 八、常见问题

- **前端接口 404 / 跨域**：确认后端已在 8080 启动；开发环境请通过 `npm run dev` 访问 5173 端口（由 Vite 代理 `/api`）。
- **启动时提示数据库连接失败**：检查 MySQL 服务是否启动、`job_radar` 库是否已创建、账号密码是否与 `application.yml` 一致。
- **登录提示用户名或密码错误**：演示数据仅在首次启动且 `demo` 用户不存在时写入；如曾手动删改过数据，请重新执行 `schema.sql` 与 `data.sql` 后重启后端。
- **演示数据没有出现**：确认 `skill` 表非空（先执行 `data.sql`），再重启后端。
