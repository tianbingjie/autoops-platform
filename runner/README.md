# AutoOps Runner

Runner 必须部署在独立网络区并使用低权限系统账号。控制面只向 Runner 下发已经登记的相对 Playbook 路径、版本、目标快照和白名单参数。

必需环境变量：`AUTOOPS_URL`、`RUNNER_ID`、`RUNNER_TOKEN`、`PLAYBOOK_ROOT`、`ANSIBLE_SSH_USER`、`ANSIBLE_PRIVATE_KEY_FILE`。

SSH 私钥应通过容器 Secret 或只读文件挂载到 Runner，不得写入平台数据库、镜像或环境配置文件。生产环境必须保持 SSH host key 校验，并预先维护 `known_hosts`。
