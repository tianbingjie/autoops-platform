# API 摘要

所有管理 API 使用 `Authorization: Bearer <token>`，所有响应返回 `X-Request-Id`。错误统一为包含 `status`、`message`、`path` 和 `requestId` 的 JSON。

| 资源 | 主要接口 | 权限 |
| --- | --- | --- |
| 认证 | `POST /api/auth/login`、`GET /api/auth/me` | 登录开放，个人信息需认证 |
| API Token | `GET/POST /api/api-tokens`、`DELETE /api/api-tokens/{id}`、`GET /api/api-tokens/available-permissions` | 仅交互登录会话；Token 自身不能签发 Token |
| 用户 | `GET/PATCH /api/users`、`GET /api/roles` | `user:read` / `user:write` |
| 数据范围 | `GET/PATCH /api/users/{id}/scopes` | `user:read` / `user:write` |
| CMDB | `GET/POST/PUT /api/assets`、`PATCH /api/assets/{id}/status`、`POST /api/assets/imports/preview`、`POST /api/assets/imports/{batchId}/commit` | `asset:read` / `asset:write` |
| SSH 凭据 | `GET/PUT/DELETE /api/assets/{id}/connection`、`POST /api/assets/{id}/ssh-host-key/scan` | `asset:credential` |
| 资产监控 | `POST /api/assets/{id}/connection/test`、`GET /api/assets/{id}/monitor/history` | `asset:connect` / `asset:read` |
| Web SSH | `POST /api/assets/{id}/terminal/tickets`、`WS /ws/ssh-terminal` | `asset:console`；WS 使用一次性票据 |
| SFTP 文件 | `POST /api/assets/{id}/files/upload`、`GET /api/assets/{id}/files/download` | `asset:file:write` / `asset:file:read`；必须绑定本人在线终端会话 |
| 在线会话/录像 | `GET /api/terminal-sessions`、`POST /api/terminal-sessions/{id}/disconnect`、`GET /api/terminal-sessions/{id}/recording` | `asset:terminal:manage` |
| 监控告警 | `/api/alert-rules`、`/api/alerts`、`POST /api/alerts/{id}/acknowledge|silence|resolve|incident` | `monitor:read/write`、`alert:handle` |
| 维护窗口 | `GET/POST /api/maintenance-windows`、`POST /api/maintenance-windows/{id}/disable` | `monitor:read/write` |
| 应用拓扑 | `/api/applications`、`/api/applications/{id}/services`、`PUT /api/services/{id}/links` | `topology:read/write` |
| 快捷命令 | `GET/POST /api/quick-commands`、`PATCH /api/quick-commands/{id}/status`、`POST /api/quick-commands/execute` | `quick-command:read/manage/execute` |
| 作业管理 | `GET/POST /api/job-schedules`、`POST /api/job-schedules/{id}/run|disable` | `schedule:read/write`；立即运行使用 `job:execute` |
| 临时访问 | `GET/POST /api/access-requests`、`POST /api/access-requests/{id}/review|revoke` | `access:read/request/approve` |
| 工单 | `GET/POST /api/work-orders`、审批、开始、解决、关闭、评论 | `workorder:read/create/manage/approve` |
| 快速诊断兼容接口 | `GET /api/assets/{id}/console/commands`、`POST /api/assets/{id}/console/execute` | `asset:console` |
| 模板 | `GET/POST /api/job-templates` | `template:read` / `template:write` |
| 作业 | `GET/POST /api/jobs` | `job:read` / `job:create` |
| 审批 | `POST /api/jobs/{id}/approve|reject` | `job:approve` |
| 执行 | `POST /api/jobs/{id}/queue|cancel` | `job:execute` / `job:cancel` |
| 审计 | `GET /api/audit-logs`、`GET /api/audit-logs/export` | `audit:read` |
| Runner 管理 | `GET/POST /api/runners` | `runner:manage` |
| Runner 工作 | `/api/runner-work/**` | Runner ID、token 与任务 lease token |

创建任务必须提供唯一 `requestKey`。重复提交相同 key 返回已有任务，不会重复创建。生产资产或高风险模板自动进入 `PENDING_APPROVAL`，且申请人不能审批自己的任务。

资产 CSV 必须使用平台固定表头和 UTF-8 编码，单文件不超过 1 MB/500 行，标签用 `|` 分隔。预检返回 `batchId`、有效/错误行数和逐行错误；只有零错误、未超过 30 分钟且由当前用户创建的批次可确认提交。确认采用单事务，任一唯一约束并发冲突都会整批回滚。

Runner 上报必须覆盖目标快照中的全部资产且资产编号不能重复。最终状态由逐主机结果计算：全成功为 `SUCCEEDED`，成功与其他结果并存为 `PARTIAL`，无成功目标为 `FAILED`。

审计列表和导出支持 `actor`、`action`、`resourceType`、ISO-8601 `from/to`。CSV 导出按时间倒序，最多 10,000 条；若被截断，响应头 `X-Export-Truncated` 为 `true`。

SSH 连接配置的 `authType` 为 `PASSWORD` 或 `PRIVATE_KEY`。读取接口只返回认证类型、用户名、主机指纹、监控开关和版本，永不回传密码、私钥或口令；更新已有配置时敏感字段留空表示保留原值，并必须提交当前 `version`。首次保存前应扫描主机公钥，并通过服务器侧或可信渠道核对返回的 `SHA256:` 指纹。

监控状态为 `UNKNOWN`、`HEALTHY`、`WARNING` 或 `UNREACHABLE`。检测命令由服务端固定，不接受用户 Shell；历史接口 `size` 范围为 1～200。

Web SSH 首先通过 JWT 调用票据接口。响应中的 `ticket` 仅 30 秒有效且只能消费一次，`webSocketPath` 用于建立同源 WebSocket。连接建立后协议如下：浏览器发送 `{ "type":"input", "data":"..." }`、`{ "type":"resize", "cols":120, "rows":32 }`、`ping` 或 `close`；服务端以二进制帧返回 PTY 原始输出，以 JSON 文本返回 `connecting/ready/error/closed/pong` 控制事件。资产密码和私钥只在控制面解密，不进入 WebSocket 或浏览器。

SFTP 上传使用 `multipart/form-data`，字段为 `sessionId`、`remoteDirectory`、`overwrite` 和 `file`；下载使用 `sessionId` 与 `remotePath` 查询参数。服务端要求会话状态为 `ONLINE`，且会话操作者和资产必须与请求一致；生产资产还会重新校验临时访问授权。路径必须是 Linux 绝对路径且不能含 `..`，并受上传/下载允许根目录约束。上传先写同目录随机临时文件，完整传输后再重命名；默认上传 50 MB、下载 100 MB、全局 10 个并发传输。成功或失败均写审计，成功记录字节数和 SHA-256，不记录文件内容。

快捷命令执行请求包含 `command`、`workingDirectory`、`timeoutSeconds`、`assetIds`、原因/工单和并发/批次/失败策略。命令会先经 `SshCommandPolicy` 白名单解析，再由内置不可变 Playbook 交给 Runner；直接创建普通任务也不能绕过这次服务端复核。包含生产资产时照常进入审批。

作业定义的 `triggerType` 为 `MANUAL` 或 `CRON`。手动作业的 `cronExpression` 为 `null`，通过 `/{id}/run` 立即实例化任务；周期作业使用 Spring 六段 Cron、时区和可选执行窗口。每次运行都会重新执行资产范围、维护窗口和审批规则，并在定义上记录最近任务、结果及下次运行时间。

原白名单快速诊断接口暂时作为 API 兼容能力保留；管理端已切换为完整 Web SSH，不再调用该接口。

API Token 使用 `aop_` 前缀并通过同一个 Bearer 头传递。服务端只保存 SHA-256 摘要，明文仅在创建响应中出现一次；权限必须是签发用户当前权限的子集，可设置过期时间并即时撤销。自动化调用应设置短有效期和最小权限，令牌写入企业 Secret 管理系统。
