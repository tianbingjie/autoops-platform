#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 1 || ! "$1" =~ ^[a-zA-Z0-9_][a-zA-Z0-9_.-]{0,127}$ ]]; then
  echo "用法: $0 <镜像标签>" >&2
  echo "示例: $0 V1.0" >&2
  exit 1
fi

command -v podman >/dev/null || { echo "错误: 未安装 podman" >&2; exit 1; }
command -v sha256sum >/dev/null || { echo "错误: 未安装 sha256sum" >&2; exit 1; }

PROJECT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
TAG="$1"
REGISTRY="172.27.98.88/autoops-platform"
IMAGES=(
  "$REGISTRY/autoops-backend:$TAG"
  "$REGISTRY/autoops-frontend:$TAG"
  "$REGISTRY/autoops-runner:$TAG"
)

for image in "${IMAGES[@]}"; do
  podman image inspect "$image" >/dev/null
done

EXPORT_DIR="$(mktemp -d "$PROJECT_DIR/.autoops-export.XXXXXX")"
trap 'rm -rf -- "$EXPORT_DIR"' EXIT
cd "$EXPORT_DIR"
podman save --multi-image-archive --format docker-archive \
  -o autoops-app-images.tar "${IMAGES[@]}"
sha256sum autoops-app-images.tar > autoops-app-images.tar.sha256
sha256sum -c autoops-app-images.tar.sha256
mv -f -- autoops-app-images.tar "$PROJECT_DIR/autoops-app-images.tar"
mv -f -- autoops-app-images.tar.sha256 "$PROJECT_DIR/autoops-app-images.tar.sha256"
printf '导出完成: %s/autoops-app-images.tar\n' "$PROJECT_DIR"
