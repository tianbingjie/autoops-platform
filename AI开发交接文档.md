# AutoOps AI 开发交接文档

> 更新时间：2026-09-02
> 用途：为后续 AI、开发人员和评审人员提供统一上下文。开始优化前先阅读本文，再按任务查阅 `开发计划.md`、`docs/api.md` 和 `docs/operations.md`。

## 1. 一分钟了解项目

AutoOps 是面向中型企业 Linux 生产环境的自动化运维控制面，预期管理约 300～3000 台主机、5～30 名运维和审计人员。

核心目标不是“远程执行命令”，而是形成下面的受控闭环：

```text
登录认证 → RBAC/资产范围校验 → 选择资产 → 选择不可变模板
        → 风险审批 → 独立 Runner 执行 → 逐主机结果 → 审计追踪
```

当前仓库已具备可运行的生产运维闭环，采用“模块化单体控制面 + 独立 Runner”架构。除 CMDB、监控和完整 Web SSH 外，已实现受控 SFTP、快捷命令收藏/批量执行、手动/Cron 可复用作业、在线会话治理、录像回放、高危命令控制、临时生产访问、告警事件、维护窗口、应用拓扑、工单变更、告警转故障和 API Token。批量操作仍只能走受控模板和 Runner。企业身份源、外部密钥系统、不可变对象存储、统一监控日志平台和高可用基础设施仍需结合现场环境接入。

## 2. 后续 AI 的推荐启动顺序

1. 阅读本文，确认需求属于已实现能力、技术债还是企业系统接入。
2. 阅读 `README.md` 获取启动入口；涉及架构时阅读 `开发计划.md`。
3. 涉及接口时阅读 `docs/api.md`；涉及生产部署时阅读 `docs/operations.md`。
4. 修改前先定位相关领域目录和测试，不要重写已工作的垂直切片。
5. 修改后至少运行对应测试；涉及跨模块契约时运行全部验证命令。
6. 更新本文的“当前状态、已知限制、验证记录”，避免文档再次失真。

可以直接给下一次 AI 使用以下提示：

```text
请先完整阅读仓库根目录的《AI开发交接文档.md》，再阅读与任务相关的现有代码和测试。
不要破坏文档中的生产安全不变量。先说明你确认的现状和本次边界，再实施修改、补充测试并更新交接文档。
```

## 3. 当前技术栈与运行形态

| 层次 | 当前实现 | 说明 |
| --- | --- | --- |
| 管理端 | Vue 3、TypeScript、Vite、Element Plus、Pinia、Axios、xterm.js | Node.js 22.12+，CI/镜像使用 Node.js 24 |
| 控制面 | Java 17、Spring Boot 4.1、Spring Security、Spring Data JPA、Spring WebSocket、SSHJ 0.40 | 模块化单体，REST API + Web SSH PTY 桥接 |
| 数据库 | MySQL 8.4 | 生产 `ddl-auto=validate`，显式执行 V1～V16 SQL |
| 测试库 | H2 | 后端集成测试使用独立 `schema.sql` |
| 执行器 | Python 标准库客户端、ansible-playbook、OpenSSH | 独立容器、独立令牌、低权限 SSH 账号 |
| 交付 | Docker Compose、Nginx、GitHub Actions | Compose 用于单机/开发交付；生产应使用 HA 基础设施 |

当前没有引入 Redis、消息队列、Flyway、Actuator、对象存储 SDK 或企业 OIDC SDK。规划文档中出现这些组件时，应视为演进目标，不是当前事实。

## 4. 当前架构

```text
浏览器
  │
  ▼
Nginx / Vue 管理端 ── /api + /ws 反向代理 ── Spring Boot 控制面
                                             ├── 固定监控 / Web SSH PTY / SSHJ ── Linux 主机
                                             │
                                             ▼
                                          MySQL 8
                                             ▲
                                             │ 任务领取、租约、结果上报
                                      独立 Runner 容器
                                             │
                                             ▼
                                    Ansible / SSH / Linux 主机
```

- 控制面维护用户、权限、资产、加密 SSH 凭据、监控快照/历史、模板、审批、任务、Runner 元数据和审计。
- 控制面为资产监控和人工 Web SSH 会话发起 SSH；浏览器先用 JWT 申请 30 秒一次性票据，资产凭据只在服务端解密。兼容的快速诊断接口仍通过 `SshCommandPolicy`。批量变更仍全部由独立 Runner 执行。控制面不保存 Runner 原始令牌。
- Playbook 位于 `ansible/revisions/<revision>/`，任务引用不可变 revision 和受控相对路径。
- Web SSH 录像当前写入独立文件卷，数据库保存对象键、SHA-256 和大小；完整 Ansible 输出尚未接入对象存储，数据库只保存最多 4000 字符摘要和逐主机结果。

## 5. 已实现功能

### 5.1 认证、权限和数据范围

- JWT 登录、当前用户查询、可配置自助注册、管理员引导初始化。
- 密码最低 12 位且必须同时包含字母和数字。
- 登录失败按用户名和来源 IP 限制为 15 分钟内最多 5 次。
- 用户可被禁用；不能在当前会话中禁用自己。
- 五类角色：`ADMIN`、`OPS_MANAGER`、`OPERATOR`、`AUDITOR`、`VIEWER`。
- 权限粒度覆盖资产、用户、审计、模板、任务和 Runner。
- 非 `asset:all` 用户按环境、业务单元和标签范围查询、选择资产。
- 生产环境默认关闭注册，管理员账号通过环境变量初始化。
- 支持个人 API Token：`aop_` 前缀、SHA-256 摘要落库、权限不得超过签发人、可过期/撤销、明文仅创建时返回。API Token 没有 `INTERACTIVE_LOGIN` 权限，不能签发新 Token。

角色基线：

| 角色 | 核心能力 |
| --- | --- |
| ADMIN | 当前全部权限；生产落地时建议进一步拆分平台管理与生产审批 |
| OPS_MANAGER | 资产、审计、模板、任务审批执行、Runner 管理 |
| OPERATOR | 范围内资产查看、任务申请/执行/取消 |
| AUDITOR | 全资产只读、模板/任务只读、审计查询 |
| VIEWER | 范围内资产、模板和任务只读 |

### 5.2 CMDB

- 主机资产创建、更新、详情、组合筛选、排序和稳定分页。
- `asset_code` 不可变；资产编码、hostname、管理 IP 均有唯一约束。
- 管理 IP 格式、SSH 端口和字段长度校验。
- 环境、业务、机房、区域、负责人、重要等级、OS、标签等字段。
- 使用 JPA version 乐观锁防止并发静默覆盖。
- 生命周期：`ONLINE → MAINTENANCE/OFFLINE`，`MAINTENANCE → ONLINE/OFFLINE`，`OFFLINE → ONLINE/RETIRED`；`RETIRED` 不可恢复。
- 退役资产不能作为新任务目标，历史任务仍保留目标快照。
- 资产变更写入审计日志。
- 支持 UTF-8 CSV 批量导入：固定模板、最多 1 MB/500 行、逐行字段/枚举/IP/文件内重复/数据库唯一性预检；预检批次持久化 30 分钟，全部通过后由原创建人确认，事务性全量提交。

### 5.3 资产 SSH 连接与运行监控

- 每台资产可选择 `PASSWORD` 或 `PRIVATE_KEY` 认证；私钥支持可选口令。
- 密码、私钥和口令由 `CREDENTIAL_MASTER_KEY` 使用 AES-256-GCM 加密，随机 IV，并以资产 ID/字段用途作为 AAD；API 永不回传原文。
- 连接前强制使用保存的 `SHA256:` 主机公钥指纹校验，指纹扫描结果必须通过服务器侧或可信渠道人工核对。
- 独立权限：`asset:credential` 管理凭据，`asset:connect` 手动检测，`asset:console` 使用 Web SSH；票据签发前继续执行资产数据范围校验。
- 手动或周期检测仅运行服务端固定命令，采集 SSH 延迟、1 分钟负载、内存、根分区、uptime；不接受任意 Shell 参数。
- 当前状态 `UNKNOWN/HEALTHY/WARNING/UNREACHABLE`，保存最新快照与历史；默认每 60 秒检测，历史保留 30 天，使用有界线程池并防止同一资产重叠检测。
- Web SSH 使用 xterm.js 和 SSH PTY，支持连续 Shell、交互程序、ANSI、窗口缩放、全屏、复制粘贴、重连和 keepalive。默认每用户 3 个、全局 50 个并发会话，空闲 30 分钟、最长 4 小时。
- Web SSH 记录票据签发及会话起止、来源 IP、资产、会话 ID、结束原因、持续时间和流量；管理员可查看在线会话并强制断开。终端输入/输出以 NDJSON 写入独立卷，支持浏览器回放、保留期、大小上限和 SHA-256 校验。
- SFTP 上传/下载只能绑定当前操作者的在线终端会话，并使用独立 `asset:file:read/write` 权限；生产访问重新校验临时授权。默认上传 50 MB、下载 100 MB，路径受根目录约束，上传采用同目录临时文件后原子重命名，传输结果和 SHA-256 写审计。
- 交互输入按行执行高危命令策略，默认 `BLOCK`；识别命中时写审计并阻断。白名单快速诊断 API 暂时保留作兼容能力。
- 生产资产终端需要有效的临时访问申请，由不同人员审批，支持到期失效和提前撤销。
- 默认拒绝 unspecified、link-local、multicast 和 loopback 地址，退役资产不检测。若开发联调确需本机 SSH，显式设置 `app.asset-monitor.allow-loopback=true`，生产禁止开启。

### 5.4 模板、任务和审批

- 模板包含名称、描述、Playbook 路径、Git revision、风险等级、审批要求和参数白名单。
- 内置模板：连通性、facts、磁盘检查、服务检查、服务重启、faillock 账号解锁。
- 创建任务使用唯一 `requestKey` 保证幂等；重复 key 返回已有任务。
- 创建时生成资产目标快照，单任务最多 200 台主机。
- 参数必须在模板白名单内，不能由 API 传入任意命令或任意 Playbook 路径。
- 包含生产资产或使用高风险模板时强制审批。
- 申请人不能审批自己的任务，支持批准、拒绝、入队和取消。
- 当前任务状态：

```text
PENDING_APPROVAL → APPROVED → QUEUED → RUNNING → SUCCEEDED/PARTIAL/FAILED/TIMED_OUT
        │                         │             └→ CANCELED
        └→ REJECTED              └→ CANCEL_REQUESTED → CANCELED
```

Runner 必须恰好上报全部目标且不能重复；全部成功为 `SUCCEEDED`，成功与失败/不可达/跳过并存为 `PARTIAL`，全部未成功为 `FAILED`。当前没有单独的 `DRAFT` 状态。

快捷命令提供内置诊断项、个人/共享收藏、工作目录、10/30/60 秒超时和多资产批量执行。命令必须通过 `SshCommandPolicy`，JobService 对内置快捷命令 Playbook 再次复核并转换为服务端控制的远端命令；不能注入任意 Shell。

作业管理支持把模板、资产、参数、原因/工单、并发/批次和失败策略保存为 `MANUAL` 或 `CRON` 可复用定义。手动作业可立即运行；周期作业支持六段 Cron、时区和执行窗口。每次运行重新校验资产范围、维护窗口和审批规则并记录来源作业、最近任务与下一次运行时间。

### 5.5 Runner

- 管理员创建 Runner 时只返回一次原始令牌，数据库仅保存哈希。
- Runner 使用 `X-Runner-Id`、`X-Runner-Token` 认证。
- 领取任务时使用数据库锁，并产生短期 lease token。
- 结果上报额外校验 `X-Lease-Token`，避免其他 Runner 越权上报。
- 支持心跳、禁用、任务超时、取消控制、进程组终止和逐主机结果上报。
- Runner 校验 Playbook 必须位于配置的 revision 根目录内，以参数文件和临时 inventory 调用 `ansible-playbook`，不使用 shell 拼接。
- SSH host key checking 默认开启，生产必须维护 `known_hosts`。
- Runner 解析 Ansible `PLAY RECAP` 生成真实逐主机状态；仅失败目标进入下一次重试，已成功目标不会重复执行；长任务会续租，避免固定 5 分钟误超时。

### 5.6 监控、拓扑与工单

- 监控规则覆盖可用性、延迟、负载、内存、磁盘；事件支持 PENDING/FIRING/ACKNOWLEDGED/RESOLVED、确认、静默、手工恢复和 Webhook。
- 维护窗口支持全局、资产、环境、业务单元范围；窗口内抑制可用性告警并阻止普通作业选中目标。
- 应用、服务、资产绑定和服务依赖形成“应用—服务—主机”拓扑。
- 变更单、故障单、服务请求支持资产/作业关联、乐观锁、职责分离审批、开始/解决/关闭/评论、SLA 和事件时间线。
- 告警事件可幂等转为故障单，按告警等级设置优先级与 SLA，并保存双向关联。

### 5.7 审计、通知和通用能力

- 登录成功/失败、用户权限、资产、模板、任务、Runner 等关键行为写审计记录。
- 审计支持操作人、动作、资源类型和时间范围筛选，并可导出最多 10,000 条 UTF-8 CSV；包含公式注入防护和截断响应头，导出行为自身写审计。
- 请求链路使用 `X-Request-Id`，错误响应统一包含 `requestId`。
- `/api/system/health` 检查应用和数据库状态。
- 可配置 `NOTIFICATION_WEBHOOK_URL`，发送待审批和任务失败事件。
- 列表接口返回稳定的 `PageResponse`，避免直接暴露框架分页内部结构。

### 5.8 管理端

- 页面：登录、概览、资产、快捷命令、模板、作业管理、执行历史、监控、拓扑、工单、临时访问、在线会话、审计、用户和 Runner。快捷命令页支持收藏与多资产批量执行；作业管理页支持手动/Cron 定义和立即运行；资产终端内含 SFTP 侧栏。
- 路由按页面懒加载，Axios 自动附加 JWT，401 时清理会话。
- Nginx 提供 SPA 回退、`/api` 反向代理和基础安全响应头。
- 当前权限主要由后端强制执行；前端按钮级权限体验仍可继续细化。

## 6. 生产安全不变量

后续优化不得破坏以下规则：

1. 浏览器永不直接取得 SSH 凭据或直连资产；Web SSH 必须通过短期一次性票据、资产范围、RBAC、主机指纹、会话限制和审计。批量作业仍禁止“任意 Shell”与任意 Playbook 路径，监控命令必须固定。
2. 所有权限和资产范围必须在后端校验，不能只依赖前端隐藏按钮。
3. 生产目标或高风险模板未经审批不得入队，申请人与审批人必须分离。
4. 任务目标、参数和模板 revision 必须形成快照，已运行记录不得随资产或模板更新而变化。
5. 任务创建和 Runner 上报保持幂等；状态只能按显式状态机迁移。
6. SSH 私钥、数据库密码、JWT secret、Runner token 不写数据库明文字段、日志、审计或前端响应。
7. Runner 原始令牌只显示一次，任务 lease token 只允许对应 Runner 使用。
8. 生产数据库禁止 `ddl-auto=update/create`，只能使用显式、可评审、可回滚的迁移。
9. 退役资产保留历史引用，不允许物理删除造成审计断链。
10. 取消、超时或 Runner 失联后不得自动重跑生产变更，必须先确认目标机实际状态。

## 7. 代码和文档地图

```text
backend/ops/src/main/java/com/company/ops
  asset/         CMDB 实体、查询、范围过滤与接口
  audit/         审计记录与查询
  auth/          登录、JWT、认证过滤器和登录限流
  common/        请求 ID、分页、统一异常响应
  config/        SecurityConfig、角色权限初始化、启动引导
  notification/  Webhook 通知
  quickcommand/  快捷命令收藏、白名单校验和批量任务生成
  schedule/      手动/Cron 可复用作业定义与调度
  runner/        Runner 管理、领取、租约、上报和超时
  system/        健康检查
  task/          模板、任务、审批和状态机
  user/          用户、角色、权限和资源范围

frontend/src
  api.ts         Axios 实例和统一拦截
  router.ts      登录守卫与页面懒加载
  stores/auth.ts 登录状态
  views/         各业务页面

runner/autoops_runner.py                 Runner 主程序
ansible/revisions/builtin-v1/builtin/    内置不可变 Playbook
deploy/db/mysql/V*.sql                   生产版本化 DDL
deploy/docker-compose.yml                本地/单机编排
deploy/backup.sh、restore.sh             备份恢复
.github/workflows/ci.yml                 后端、前端、Runner CI
```

重要文档：

- `README.md`：项目入口和启动方式。
- `开发计划.md`：目标架构、里程碑和设计原则。
- `docs/api.md`：API 与权限摘要。
- `docs/operations.md`：上线检查、备份恢复、告警和故障处置。
- `docs/生产运维平台功能蓝图.md`：堡垒机增强和中型企业生产功能域路线图。
- `runner/README.md`：Runner 配置和安全要求。

## 8. 配置约定

控制面关键环境变量：

| 变量 | 用途 | 生产要求 |
| --- | --- | --- |
| `DB_URL/DB_USERNAME/DB_PASSWORD` | MySQL 连接 | 使用独立最小权限账号和 Secret 注入 |
| `JWT_SECRET` | JWT HMAC 签名 | 至少 32 个随机字节，定期轮换 |
| `JWT_EXPIRATION_SECONDS` | access token 有效期 | 默认 7200 秒，接入 OIDC 后由身份策略统一 |
| `CREDENTIAL_MASTER_KEY` | 资产 SSH 凭据 AES-256-GCM 主密钥 | 必须为 32 个随机字节的 Base64，仅通过 Secret 注入 |
| `ADMIN_USERNAME/ADMIN_EMAIL/ADMIN_PASSWORD` | 首次管理员引导 | 创建后从编排环境移除密码 |
| `AUTH_REGISTRATION_ENABLED` | 自助注册 | 生产必须为 `false` |
| `RUNNER_LEASE_SECONDS` | 任务租约 | 默认 300 秒，需大于正常轮询间隔 |
| `NOTIFICATION_WEBHOOK_URL` | 企业通知网关 | 可选，目标应在可信内网 |
| `ASSET_MONITOR_ENABLED` | 是否启用周期资产检测 | 默认 `true`；多控制面实例部署前需避免重复调度 |
| `ASSET_MONITOR_SCAN_DELAY_MILLIS` | 周期检测间隔 | 默认 60000，按资产量和 SSH 限流评估 |
| `ASSET_MONITOR_POOL_SIZE` | 检测线程池上限 | 默认 10，禁止使用无界线程池 |
| `ASSET_MONITOR_HISTORY_RETENTION_DAYS` | 监控历史保留天数 | 默认 30，结合数据量和审计要求调整 |
| `SSH_CONSOLE_COMMAND_TIMEOUT_MILLIS` | 受控控制台单命令超时 | 默认 15000，不允许由前端覆盖 |
| `WEB_SSH_TICKET_TTL_SECONDS` | Web SSH 一次性票据有效期 | 默认 30 秒 |
| `WEB_SSH_IDLE_TIMEOUT_SECONDS` / `WEB_SSH_MAX_SESSION_SECONDS` | 空闲/最大会话时长 | 默认 1800 / 14400 秒 |
| `WEB_SSH_MAX_SESSIONS_PER_USER` / `WEB_SSH_MAX_GLOBAL_SESSIONS` | 用户/平台会话配额 | 默认 3 / 50 |
| `WEB_SSH_ALLOWED_ORIGIN_PATTERNS` | 允许建立 WebSocket 的前端 Origin | 生产必须设置为实际 HTTPS 域名 |
| `SFTP_ENABLED` / `SFTP_UPLOAD_ENABLED` | 文件传输与上传总开关 | 未接入内容安全系统时可单独关闭上传 |
| `SFTP_MAX_UPLOAD_BYTES` / `SFTP_MAX_DOWNLOAD_BYTES` | 单文件大小限制 | 默认 50 MB / 100 MB |
| `SFTP_UPLOAD_ALLOWED_ROOTS` / `SFTP_DOWNLOAD_ALLOWED_ROOTS` | 远程允许根目录 | 生产按账号和目录最小化 |

Runner 关键变量：`AUTOOPS_URL`、`RUNNER_ID`、`RUNNER_TOKEN`、`PLAYBOOK_ROOT`、`ANSIBLE_SSH_USER`、`ANSIBLE_PRIVATE_KEY_FILE`。

配置原则：仓库只提交 `.env.example`，禁止提交真实 `.env`、私钥、令牌、数据库备份和目标机 inventory。

## 9. 构建、测试和启动

前置要求：JDK 17+、Node.js 22.12+、Python 3、Docker Compose v2。CI 和前端镜像使用 Node.js 24。

完整验证：

```bash
cd backend/ops
./mvnw test

cd ../../frontend
npm ci
npm run build

cd ..
python3 -m py_compile runner/autoops_runner.py
python3 -m unittest -q runner/test_autoops_runner.py
bash -n deploy/db/init/00_apply_migrations.sh deploy/backup.sh deploy/restore.sh
docker compose --env-file deploy/.env.example -f deploy/docker-compose.yml config
```

最近一次验证结果（2026-09-02）：

- 后端 30 个测试通过，0 failure，0 error；新增覆盖 SFTP 路径/大小/会话约束、快捷命令白名单与批量入队、手动作业定义与立即运行。
- 前端类型检查和生产构建通过。
- Runner Python 编译及 2 个单元测试通过，覆盖 recap 解析与无 recap 回退。
- 数据库迁移现为 V1～V16；V16 新增快捷命令表并将作业定义扩展为 `MANUAL/CRON`。当前试用 MySQL 已应用 V16，后端以 `ddl-auto=validate` 启动并报告数据库 `UP`；其他已有环境升级时仍须通过变更流程显式补跑 V15/V16。
- 全新 MySQL 容器通过 `deploy/db/init/00_apply_migrations.sh` 使用版本号排序执行迁移，避免字典序把 V10 排在 V2 前；该机制只处理空数据卷，已有数据库仍须由变更流程显式补跑新版本。
- Playwright 真实浏览器完成快捷命令保存、测试资产批量提交（任务 `QUEUED`）、手动作业创建和立即运行（来源作业关联正确）；修复缺失组件注册后控制台为零 warning/error。截图保存在 `output/playwright/`。
- 备份/恢复脚本语法与 Compose 配置解析通过。
- 已使用用户提供的私钥资产完成 SSH 指纹、状态监控和终端联调；每个新环境仍需覆盖密码、带口令私钥、超时与指纹变化。尚未执行 Playbook syntax-check。
- 前端 Element Plus 公共 chunk 约 900 KB，存在构建体积告警但不影响运行。

本地容器启动：

```bash
cd deploy
cp .env.example .env
# 将所有 replace-with-* 值替换为相互独立的强随机值
docker compose up --build -d mysql backend frontend
```

浏览器访问 `http://localhost:8080`。Runner 必须先由管理员创建并妥善保存只显示一次的令牌，再准备低权限 SSH 私钥和 `known_hosts` 后启用 profile。

## 10. 测试基线

当前后端测试共 30 项：

- `AuthFlowTests`：注册、登录、当前用户和错误认证。
- `AssetFlowTests`：资产创建、查询、唯一性/权限、生命周期，以及密码/私钥配置的加密落库和响应脱敏。
- `SshAssetClientTests`：生成公钥并验证平台计算的 `SHA256:` 指纹可被 SSHJ 校验器接受。
- `SensitiveDtoRedactionTests`：密码、私钥、JWT、Runner token、lease token 和任务参数不得出现在 DTO 调试字符串中。
- `SshCommandPolicyTests`：允许固定/有限参数诊断命令，并拒绝 Shell 拼接、任意文件读取和服务变更。
- `JobFlowTests`：生产任务申请、职责分离审批、入队、Runner 领取、完整目标校验和部分成功上报闭环。
- `AssetImportAndAuditTests`：CSV 预检/确认提交、错误行阻断、审计 CSV 导出与公式注入防护。
- `OpsApplicationTests`：Spring 上下文和基础启动。
- `TerminalCommandRiskPolicyTests`：高危命令识别与普通命令放行。
- `ProductionFeaturesTests`：临时访问、维护窗口、告警转故障及变更双人审批。
- `ApiTokenFlowTests`：最小权限、不可递归签发和即时撤销。
- `SftpPathPolicyTests` 与 `AssetFlowTests`：绝对路径/根目录/穿越拒绝、会话绑定和上传大小限制。
- `QuickCommandAndJobManagementTests`：收藏与执行白名单命令、任意 Shell 拒绝、手动作业保存和立即入队。

新增功能至少补充以下测试之一：

- 状态迁移的正常路径和非法路径。
- 权限不足、越过资产范围、申请人自审等负向场景。
- requestKey、Runner 上报和重复回调的幂等场景。
- 并发修改、租约超时和控制面重启后的恢复场景。
- 敏感信息不出现在 API、日志和审计中的场景。

## 11. 已知限制与推荐迭代顺序

### P0：结合企业现场后必须完成

1. 接入企业 OIDC/LDAP 与 MFA，使用成熟 JOSE/OIDC 库替换自实现 JWT 生命周期；设计密钥轮换和会话撤销。
2. 接入 Vault/KMS/Secret Manager，数据库只保留凭据引用，并实现短期动态凭据；迁移前补充当前 `CREDENTIAL_MASTER_KEY` 的版本化轮换和重加密方案。
3. 在企业测试区同时覆盖密码、无口令私钥、带口令私钥、主机指纹变化、网络超时和指标解析，再运行 Ansible syntax-check、失败/取消/超时、分批重试和幂等回归。
4. 对 MySQL 迁移、备份、时间点恢复执行真实演练；接入企业 Maven 镜像后由 Flyway 托管现有基线 SQL。
5. 完成 HTTPS Ingress/WAF、Runner 网络隔离、最小 sudo、依赖/镜像扫描和正式安全评审。
6. 执行 3000 台资产分页、200 目标任务、并发 Runner 和数据库故障的容量/恢复测试。

### P1：平台能力增强

1. 完整作业日志通过 SSE/WebSocket 展示，并把作业日志和现有会话录像归档至 S3/OSS/MinIO 类不可变对象存储；数据库只保留摘要和校验值。
2. 增加跨作业重试来源链路；`PARTIAL` 和当前单作业内失败目标重试已经完成。
3. 在现有作业级并发/分批和维护窗口基础上增加平台级、Runner 池级、业务级配额。
4. 引入事务 Outbox 和可靠队列；多控制面实例时再引入 Redis/RabbitMQ/Kafka，不为单实例提前复杂化。
5. 将周期 SSH 监控拆为按网络域部署的专用 Worker，增加分布式调度锁、失败退避、抖动和指标聚合；现有告警规则继续复用。进一步拆分 Element Plus 公共包。
6. 增加 Webhook 签名、通知重试和企业 IM/邮件适配器；审计 CSV 证据导出已经完成。
7. SFTP 上传接入企业病毒扫描/DLP/文件类型策略；当前只有总开关、目录/大小/并发限制和审计，不能声明已完成内容安全扫描。

### P2：后续演进

- CMDB 自动发现进入待确认区，不直接覆盖人工治理字段。
- 模板发布审批、签名校验、Git Webhook 同步和回滚版本选择。
- Kubernetes、云资源和网络设备作为独立适配器加入，不侵入主机执行核心。
- SLO、OpenTelemetry、Prometheus、Loki/ELK 和值班告警联动。

## 12. 现场接入需要用户提供的信息

继续企业化优化前，应优先向用户确认：

- 企业身份源类型、issuer/LDAP 地址、组映射、MFA 和退出策略。
- Vault/KMS 产品、认证方式、Secret 路径规范和轮换周期。
- 生产/非生产网络区域、Runner 数量、出入口规则、SSH 跳板机和 sudo 白名单。
- MySQL 形态、备份平台、RPO/RTO、对象存储和日志保留周期。
- Git 服务、模板发布流程、审批系统/工单系统和消息通知平台。
- 资产量、最大批次、并发量、变更窗口、双人复核和审计保留要求。
- 部署目标是虚机、Docker、Kubernetes 还是企业 PaaS，以及域名、证书、镜像仓库和 CI/CD 约束。

没有这些现场信息时，可以继续改善仓库内通用能力和测试，但不要伪造外部系统“已接入”。

## 13. 开发决策记录

- 采用模块化单体：中型企业首期规模不足以抵消微服务的部署、事务和观测成本。
- 变更执行与控制面隔离：Ansible、sudo 和任何变更命令只进入 Runner。为满足资产在线状态需求，v1 在控制面加入 SSHJ 监控连接器，但只执行代码内固定的只读指标命令；凭据加密落库且必须校验主机指纹。规模化或多网络域部署时迁移到专用监控 Worker。
- 当前选择 MySQL：与已有驱动和 Compose 保持一致；生产 schema 使用显式版本 SQL，避免 Hibernate 自动改表。
- 当前任务队列使用数据库：先确保事务一致性和可恢复性；达到多实例并发需求后再引入可靠消息组件。
- 批量自动化不提供任意命令：通过审核过的不可变模板和参数白名单降低误操作与越权面；人工 Web SSH 作为独立堡垒机会话治理。
- 管理端按企业内部控制台的信息密度和操作闭环设计，不做公开网站式展示，也不发布到外部托管环境。

后续若改变以上决策，应在代码修改前记录原因、替代方案、迁移方式、回滚方式及对安全不变量的影响。
