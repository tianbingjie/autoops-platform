# 生产部署与运行手册

## 上线前检查

- 控制面至少两个实例并置于 HTTPS Ingress/WAF 后，后端端口不向办公网或公网暴露。
- MySQL 使用托管高可用或主从架构；开启 binlog、时间点恢复和异地备份。
- `JWT_SECRET` 至少 32 个随机字节；数据库、管理员、Runner 和 SSH 凭据相互独立。
- `CREDENTIAL_MASTER_KEY` 必须是 32 个随机字节的 Base64；仅通过 Secret 注入，丢失后现有资产 SSH 凭据不可解密。
- 生产保持 `AUTH_REGISTRATION_ENABLED=false`；首次管理员创建后从编排环境移除 `ADMIN_PASSWORD`。
- Runner 按生产/非生产和网络安全域拆池，使用无交互、最小 sudo 权限账号。
- SSH 私钥只通过 Secret 文件挂载；开启 host key 校验并维护 `known_hosts`。
- 资产监控账号必须是无交互、无 sudo 的只读低权限账号；控制面只允许访问已批准的管理网段和 SSH 端口。
- Web SSH 使用资产配置的账号并提供完整交互 Shell。账号权限必须按资产等级和人员职责设计；生产优先使用个人映射账号或限时账号，禁止多人共用 root。平台默认单用户 3 个、全局 50 个并发会话，空闲 30 分钟、最长 4 小时断开。
- Web SSH 外部入口必须是 HTTPS/WSS；生产域名需写入 `WEB_SSH_ALLOWED_ORIGIN_PATTERNS`。Nginx/Ingress 必须透传 Upgrade/Connection，并将读写超时设置为不低于最大会话时长。
- SFTP 仅允许本人在线 Web SSH 会话使用，并由 `asset:file:read/write` 分权。生产必须收紧 `SFTP_UPLOAD_ALLOWED_ROOTS` / `SFTP_DOWNLOAD_ALLOWED_ROOTS`，按制度设置大小、并发和超时；若未接入病毒扫描或内容安全网关，应设置 `SFTP_UPLOAD_ENABLED=false`。反向代理请求体上限不得小于平台上传上限。
- 当前一次性票据和在线连接索引保存在控制面进程内。部署多个控制面实例时，Ingress 必须保证“票据申请和 WebSocket 握手”落到同一实例；生产 HA 应把票据、配额和断连控制迁移到 Redis，并使用原子消费和 TTL。
- API Token 明文只显示一次；设置必要权限和有效期，存入企业 Secret 管理系统。发现泄漏时从“API 令牌”页立即撤销并检查 `API_TOKEN_*` 审计记录。
- 仅登记来自受保护 Git 分支/发布版本的 Playbook，模板路径不能由普通用户编辑。

## 数据库变更

全新 MySQL 数据卷由 `deploy/db/init/00_apply_migrations.sh` 按版本号顺序执行 `deploy/db/mysql/V*.sql`。Docker 初始化目录只会在空数据卷上执行；升级已有环境时必须先在影子库验证并备份，再按版本顺序显式执行尚未应用的 SQL，记录执行人和校验值。当前构建使用 Hibernate `validate`，不会自动修改生产表。

受网络策略影响，仓库目前使用显式版本 SQL；接入企业 Maven 镜像后应加入 Flyway，并将现有脚本登记为基线迁移。

## 备份与恢复

- 每日全量备份并配合 MySQL binlog；备份文件加密后复制到异地不可变存储。
- `deploy/backup.sh` 生成压缩备份和 SHA-256 文件。
- `deploy/restore.sh` 强制校验摘要并要求 `CONFIRM_RESTORE=autoops`，只能在隔离恢复环境先演练。
- 目标：RPO 不超过 15 分钟，RTO 不超过 2 小时；至少每季度演练一次并保存证据。

## 监控与告警

- `/api/system/health` 用于容器和负载均衡健康检查，只返回控制面和数据库状态。
- 资产页可启用 SSH 周期检测；默认每 60 秒采集连接延迟、1 分钟负载、内存、根分区和 uptime，磁盘或内存使用率达到 90% 标记为 `WARNING`，连接失败标记为 `UNREACHABLE`。
- 历史默认保留 30 天，可通过 `ASSET_MONITOR_SCAN_DELAY_MILLIS`、`ASSET_MONITOR_POOL_SIZE` 和 `ASSET_MONITOR_HISTORY_RETENTION_DAYS` 调整；多实例部署前应增加分布式调度锁或拆分专用监控 Worker，避免重复探测。
- 采集 JVM、容器、MySQL、队列深度、Runner 心跳、任务成功率和任务耗时。Maven 镜像可用后接入 Actuator/Micrometer/Prometheus。
- 对 Runner 超过 2 个心跳周期离线、任务失败/超时、待审批积压和数据库连接池耗尽告警。
- `NOTIFICATION_WEBHOOK_URL` 可接收待审批和失败任务事件；Webhook 目标应为企业内网通知网关。

## 故障处置

- 控制面重启：任务事实状态保存在数据库；未领取任务仍为 `QUEUED`。
- Runner 失联：租约到期后任务转为 `TIMED_OUT`，不得自动重跑生产变更，需人工确认目标状态。
- 部分主机失败：Runner 按作业 `retryCount` 仅重试失败目标；达到次数后保存逐主机结果。`STOP` 会跳过后续批次，`CONTINUE` 继续其他批次，禁止重复执行已成功目标。
- 数据库故障：停止任务入队，切换数据库后验证 `/api/system/health` 和最近审计记录，再恢复 Runner。

## 日志与数据保留

- 应用日志写标准输出并由平台采集，使用 `X-Request-Id` 关联；禁止记录 Authorization、Runner token、私钥和任务敏感参数。
- 审计表只允许应用账号追加和审计员读取，数据库管理员操作需由数据库审计补充。
- 资产密码、私钥和私钥口令以 AES-256-GCM 密文保存，API、审计和日志不得输出原文。当前版本不支持主密钥在线轮换；生产上线前应迁移到 Vault/KMS 或实现密钥版本与重加密流程。
- Web SSH 审计保存票据签发、会话 ID、操作者、来源 IP、资产、开始/结束、结束原因、持续时间和上下行字节数，不保存凭据。终端输入/输出按 NDJSON 写入独立文件卷，保存 SHA-256、大小和保留期并支持回放；生产 HA 应迁移到启用 Object Lock/WORM 的对象存储。高危命令按 `WEB_SSH_HIGH_RISK_COMMAND_MODE` 阻断或仅审计。
- SFTP 审计保存上传/下载方向、会话 ID、远程路径、字节数、覆盖标志和 SHA-256，不保存文件内容。上传采用临时文件后重命名，失败会清理平台创建的临时文件；外部杀毒、DLP 和文件后缀策略仍需接入企业内容安全系统。
- 白名单快速诊断兼容接口仍保存规范化命令、退出码、耗时和截断状态，不保存命令输出。
- 大体积完整 Ansible 日志的对象存储归档仍需按企业选定的 S3/OSS 产品接入；当前数据库仅保存最多 4000 字符摘要。
