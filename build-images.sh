#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 1 || ! "$1" =~ ^[a-zA-Z0-9_][a-zA-Z0-9_.-]{0,127}$ ]]; then
  echo "用法: $0 <镜像标签>" >&2
  echo "示例: $0 20261207" >&2
  exit 1
fi

command -v podman >/dev/null || { echo "错误: 未安装 podman" >&2; exit 1; }
command -v sha256sum >/dev/null || { echo "错误: 未安装 sha256sum" >&2; exit 1; }

PROJECT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
TAG="$1"
REGISTRY="172.27.98.88/autoops-platform"
ARCHIVE="$PROJECT_DIR/autoops-app-images.tar"
IMAGES=(
  "$REGISTRY/autoops-backend:$TAG"
  "$REGISTRY/autoops-frontend:$TAG"
  "$REGISTRY/autoops-runner:$TAG"
)

# 默认不将宿主机代理传入构建容器，避免 localhost 代理在容器内无法访问。
# 如需使用容器可访问的代理，可设置 BUILD_HTTP_PROXY=true。
BUILD_OPTIONS=("--http-proxy=${BUILD_HTTP_PROXY:-false}")
podman build "${BUILD_OPTIONS[@]}" -t "${IMAGES[0]}" "$PROJECT_DIR/backend/ops"
podman build "${BUILD_OPTIONS[@]}" -t "${IMAGES[1]}" "$PROJECT_DIR/frontend"
podman build "${BUILD_OPTIONS[@]}" -t "${IMAGES[2]}" "$PROJECT_DIR/runner"

bash "$PROJECT_DIR/export-images.sh" "$TAG"

printf '构建完成，镜像标签: %s\n镜像包: %s\n校验文件: %s.sha256\n' "$TAG" "$ARCHIVE" "$ARCHIVE"
