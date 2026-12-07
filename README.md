# AutoOps Platform

AutoOps 是面向中型企业 Linux 生产环境的自动化运维控制面。它把资产范围、任务模板、风险审批、隔离执行、逐主机结果和审计记录连接成一个受控闭环。

## 已实现能力

- 本地 JWT 认证、注册开关、登录限流、管理员引导和五类职责分离角色；支持最小权限、可过期、可撤销且明文只显示一次的 API Token。
- 动作权限与环境/业务/标签资产范围，生产目标强制审批。
- CMDB 主机资产、标签、生命周期、乐观锁、条件分页和变更审计；CSV 导入支持持久化预检、错误报告和确认后事务提交。
- 资产 SSH 连接配置，支持密码和带可选口令的私钥认证；保存前校验服务器 SHA-256 主机指纹。
- 资产手动检测和周期监控，采集连通性、延迟、负载、内存、根分区、运行时长并保留历史。
- Web SSH 堡垒机终端，使用 xterm.js、WebSocket 和 SSH PTY 提供完整交互 Shell；支持一次性票据、窗口缩放、全屏、复制粘贴、在线会话强制断开、录像回放、高危命令控制，以及绑定在线会话的 SFTP 上传/下载和 SHA-256 审计。
- JumpServer 风格快捷命令：内置诊断命令、个人/共享收藏、运行目录和 10/30/60 秒超时，可对多台资产按并发/批次执行并保存逐主机结果；服务端拒绝任意 Shell。
- 可复用作业管理：把模板、资产、参数和执行策略保存为手动或 Cron 作业，支持立即运行、执行窗口、生产审批、最近任务和下一次运行时间。
- 生产资产限时访问申请与双人审批，到期自动失效；工单、变更、故障、服务请求、SLA 和完整事件时间线。
- 告警规则、告警事件确认/静默/恢复、Webhook、维护窗口、告警转故障单；应用—服务—资产与服务依赖拓扑。
- 版本化 Ansible 模板、参数白名单、幂等任务申请、申请人/审批人分离、定时计划、执行窗口、并发/分批/失败停止/失败目标重试。
- Runner 独立令牌、任务租约续期、超时、取消、完整目标结果校验、`PARTIAL` 部分成功状态和真实逐主机 recap 记录。
- 审计按时间、操作人、动作和资源筛选，并可导出带公式注入防护的 UTF-8 CSV 证据。
- 内置连通性、facts、磁盘、服务检查、服务重启及账号解锁 Playbook。
- Vue 3 管理端、MySQL 版本化建表脚本、Docker Compose、备份恢复脚本和健康检查。

## 目录

```text
backend/ops       Spring Boot 控制面
frontend          Vue 3 管理端
runner            独立 Ansible Runner
ansible/revisions 不可变 Playbook 版本
deploy            数据库脚本、容器编排、备份恢复
docs              API、安全与生产运行手册
```

## 本地启动

前置要求：Docker Compose v2；源码构建后端需要 JDK 17+，前端需要 Node.js 22.12+（CI 和镜像统一使用 Node.js 24）。

1. 复制 `deploy/.env.example` 为 `deploy/.env`，为所有密码和 JWT 密钥生成独立随机值。
   `CREDENTIAL_MASTER_KEY` 必须是 32 字节随机值的 Base64，用于 AES-256-GCM 加密资产 SSH 凭据。
2. 在 `deploy` 目录运行 `docker compose up --build -d mysql backend frontend`。
3. 打开 `http://localhost:8080`，使用 `ADMIN_USERNAME` / `ADMIN_PASSWORD` 登录。
4. 在“资产”页为主机配置 SSH 账号，核对扫描出的主机指纹后测试连接、启用监控，并通过“控制台”进入 Web SSH；连接成功后可打开“文件传输”侧栏上传或下载文件。
5. 在“快捷命令”选择白名单诊断命令和目标资产，或在“作业管理”保存手动/周期作业；生产资产和高风险模板仍进入审批。
6. 在“执行器”API 创建 Runner，安全保存只显示一次的令牌；准备独立低权限 SSH 私钥和 `known_hosts` 后，再启用 runner profile。

生产环境不要直接暴露后端或 Runner 工作接口；只允许前端反向代理访问控制面，Runner 工作接口仅在控制网络开放。

## 验证

```text
cd backend/ops && ./mvnw test
cd frontend && npm ci && npm run build
python3 -m py_compile runner/autoops_runner.py
python3 -m unittest -q runner/test_autoops_runner.py
bash -n deploy/db/init/00_apply_migrations.sh deploy/backup.sh deploy/restore.sh
```

详细设计见 [开发计划.md](开发计划.md) 和 [生产运维平台功能蓝图](docs/生产运维平台功能蓝图.md)，部署与上线检查见 [docs/operations.md](docs/operations.md)。

后续使用 AI 或交接开发前，请先阅读 [AI开发交接文档.md](AI开发交接文档.md)，其中包含当前事实、生产安全不变量、验证基线、已知限制和推荐迭代顺序。
