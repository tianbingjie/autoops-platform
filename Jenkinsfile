// AutoOps Platform CI/CD
// 前置条件:
//   1. Jenkins 节点已安装 Docker,且能拉取(或通过内网镜像预热)以下工具链镜像:
//      MAVEN_IMAGE / NODE_IMAGE / PYTHON_IMAGE(见 environment 块,可用 Jenkins 全局环境变量覆盖为内网仓库地址)。
//   2. 凭据(凭据ID 通过参数传入,内网按实际修改):
//      - GIT_CREDENTIALS_ID      : GitLab 拉码凭据(Secret text 的 PAT 或 Username/Password)
//      - REGISTRY_CREDENTIALS_ID : 镜像仓库推送凭据(Username with password)
//   3. 镜像仓库地址与命名空间通过 REGISTRY 参数配置,例如 registry.corp.local/autoops。
pipeline {
  agent any

  parameters {
    string(name: 'REGISTRY', defaultValue: '172.27.98.88/autoops-platform',
           description: 'Harbor 仓库地址(含项目名)。证书为私有 CA,节点需信任该 CA 或在 daemon.json 配置 insecure-registries')
    string(name: 'REGISTRY_CREDENTIALS_ID', defaultValue: 'autoops-registry-cred',
           description: '镜像仓库推送凭据 ID(Username with password)')
    string(name: 'GIT_CREDENTIALS_ID', defaultValue: 'autoops-gitlab-cred',
           description: 'GitLab 拉码凭据 ID;多分支流水线由 SCM 自动注入时可忽略')
    string(name: 'EXTRA_TAG', defaultValue: '',
           description: '额外镜像标签(留空则只打 commit 标签;主干构建填 latest)')
  }

  options {
    timestamps()
    disableConcurrentBuilds()
    buildDiscarder(logRotator(numToKeepStr: '20'))
    timeout(time: 40, unit: 'MINUTES')
  }

  environment {
    // 离线/内网环境请把这三个镜像同步到内网仓库后,用同名 Jenkins 环境变量覆盖
    MAVEN_IMAGE  = "${env.MAVEN_IMAGE  ?: 'maven:3.9-eclipse-temurin-17'}"
    NODE_IMAGE   = "${env.NODE_IMAGE   ?: 'node:24-alpine'}"
    PYTHON_IMAGE = "${env.PYTHON_IMAGE ?: 'python:3.13-slim'}"
    // 三个业务镜像的完整名称在 prepare 阶段生成
    IMAGE_TAG    = "${env.GIT_COMMIT?.take(8) ?: env.BUILD_NUMBER}"
    BACKEND_IMAGE  = "${params.REGISTRY}/autoops-backend"
    FRONTEND_IMAGE = "${params.REGISTRY}/autoops-frontend"
    RUNNER_IMAGE   = "${params.REGISTRY}/autoops-runner"
  }

  stages {
    stage('检出代码') {
      steps {
        checkout scm
        script {
          // 浅克隆时 GIT_COMMIT 可能不完整,兜底用构建号
          def sha = sh(returnStdout: true, script: 'git rev-parse --short=8 HEAD || true').trim()
          env.IMAGE_TAG = sha ?: "build-${env.BUILD_NUMBER}"
          echo "本次镜像标签: ${env.BACKEND_IMAGE}:${env.IMAGE_TAG}"
        }
      }
    }

    stage('后端单元测试') {
      steps {
        docker.image(env.MAVEN_IMAGE).inside('-v autoops-m2:/root/.m2') {
          dir('backend/ops') {
            sh './mvnw -B -ntp test'
          }
        }
      }
    }

    stage('前端类型检查与构建') {
      steps {
        docker.image(env.NODE_IMAGE).inside('-v autoops-npm:/root/.npm') {
          dir('frontend') {
            sh 'npm ci && npm run build'
          }
        }
      }
    }

    stage('Runner 语法与单元测试') {
      steps {
        docker.image(env.PYTHON_IMAGE).inside {
          dir('runner') {
            sh '''
              python3 -m py_compile autoops_runner.py
              python3 -m unittest -q test_autoops_runner
            '''
          }
        }
      }
    }

    stage('构建镜像') {
      parallel {
        stage('backend') {
          steps { sh "docker build -t ${env.BACKEND_IMAGE}:${env.IMAGE_TAG} backend/ops" }
        }
        stage('frontend') {
          steps { sh "docker build -t ${env.FRONTEND_IMAGE}:${env.IMAGE_TAG} frontend" }
        }
        stage('runner') {
          steps { sh "docker build -t ${env.RUNNER_IMAGE}:${env.IMAGE_TAG} runner" }
        }
      }
    }

    stage('推送镜像仓库') {
      steps {
        withCredentials([usernamePassword(
            credentialsId: params.REGISTRY_CREDENTIALS_ID,
            usernameVariable: 'REG_USER', passwordVariable: 'REG_PASS')]) {
          sh '''
            set -e
            REG_HOST="${REGISTRY%%/*}"   # docker login 只认主机名,去掉 Harbor 项目路径
            echo "$REG_PASS" | docker login "$REG_HOST" -u "$REG_USER" --password-stdin
            for IMG in "$BACKEND_IMAGE" "$FRONTEND_IMAGE" "$RUNNER_IMAGE"; do
              docker push "$IMG:$IMAGE_TAG"
              if [ -n "$EXTRA_TAG" ]; then
                docker tag "$IMG:$IMAGE_TAG" "$IMG:$EXTRA_TAG"
                docker push "$IMG:$EXTRA_TAG"
              fi
            done
          '''
        }
      }
    }
  }

  post {
    always {
      script {
        // 清理本机构建产生的悬空镜像,避免磁盘膨胀(不影响已推送的镜像)
        sh 'docker image prune -f || true'
      }
    }
    success {
      echo "镜像已推送: ${env.BACKEND_IMAGE}:${env.IMAGE_TAG} / ${env.FRONTEND_IMAGE}:${env.IMAGE_TAG} / ${env.RUNNER_IMAGE}:${env.IMAGE_TAG}"
    }
  }
}
