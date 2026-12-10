# Docker开发环境

## 环境组成与当前状态

技术栈由负责人选定为Spring Boot+Vue3+MySQL。统一开发环境使用Linux容器，后端工具链为Java21/Maven3.9，前端工具链为Node22/npm，数据库为MySQL8.4；接口文档由Swagger UI展示。

后端容器启动Spring Boot，通过Flyway执行公共迁移。前端容器执行`npm ci`并启动Vue开发服务。后端健康检查访问Actuator并验证数据源，前端健康检查访问开发服务页面，MySQL检查应用账号连接和`SELECT 1`，Swagger UI检查文档站点。REQ-001联调、浏览器及测试结果见[验证报告](testing/reports/req-001.md)。

镜像已通过Docker Registry只读核验并固定清单摘要，避免同一标签更新后成员拉取到不同内容。摘要写入`compose.yaml`及两个Dockerfile，升级时一起评审更新：

| 镜像标签 | 固定摘要 |
| --- | --- |
| `maven:3.9-eclipse-temurin-21` | `sha256:99e61abcff91a9b1333463bd8451fb18495d6eba9250ac66a338b518f8278320` |
| `node:22-bookworm-slim` | `sha256:de170b39439eb0e5a3444ad7d60b015614a381e10fecae2e30ec9e735122f38d` |
| `mysql:8.4` | `sha256:76f0358884cb92d9a086d24e5671c38048d3fef40f2588703d73eb55392d6b69` |
| `swaggerapi/swagger-ui:v5.34.0` | `sha256:58c1fbf5f5cf6d2ae857e4d1296cb02192fa5de472c1cd76f58b2be99523e1d0` |

## 前置条件

- Windows安装Docker Desktop，启用WSL2后端和Linux容器；其他平台安装Docker Engine及Compose。
- 使用支持Compose Specification的Compose2.20或更高版本。
- 首次拉取镜像需要访问Docker Hub，后续Maven/npm下载依赖也需要对应网络。

## 首次启动

在仓库根目录执行：

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
docker version
docker compose version
docker compose config --quiet
docker compose up -d --build
docker compose up -d --wait --wait-timeout 300
docker compose ps
```

账号表为空时，第一次执行`up`前在本机`.env`填写`EXPRESS_BOOTSTRAP_ADMIN_NO`（小写admin加3位数字）、`EXPRESS_BOOTSTRAP_ADMIN_NAME`、`EXPRESS_BOOTSTRAP_ADMIN_PHONE`和`EXPRESS_BOOTSTRAP_ADMIN_PASSWORD`。首次登录须改密。有账号时启动跳过初始化。已有`.env`按本机配置保留，实际`.env`由Git忽略；配置检查使用`docker compose config --quiet`。

## 服务地址与连接

| 服务 | 本机入口 | 容器内地址 | 当前用途 |
| --- | --- | --- | --- |
| MySQL | `127.0.0.1:3306` | `mysql:3306` | 创建空数据库及开发用户，保留数据卷 |
| 后端 | `http://localhost:8080/api/v1` | `backend-dev:8080` | REQ-001接口和公共会话 |
| 前端 | `http://localhost:5173` | `frontend-dev:5173` | 校园驿站登录与工作台 |
| 接口文档 | `http://localhost:8081` | `api-docs:8080` | 公共Schema及REQ-001接口草案 |

端口均由`.env`调整。所有宿主机端口仅绑定`127.0.0.1`。数据库名、用户名和密码以自己的`.env`为准，后端通过`SPRING_DATASOURCE_*`读取容器连接配置。

前端通过`VITE_API_BASE_URL`访问后端，所有请求使用`credentials: 'include'`。后端的`EXPRESS_FRONTEND_ORIGIN`随Compose前端端口配置。浏览器统一用`localhost`打开，保持与CORS和Cookie配置一致。当前为单实例开发会话，后端重启后用户重新登录。

## 工具链与数据库验证

```powershell
docker compose exec backend-dev java -version
docker compose exec backend-dev mvn --version
docker compose exec frontend-dev node --version
docker compose exec frontend-dev npm --version
docker compose exec mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql --protocol=TCP -h 127.0.0.1 -u "$MYSQL_USER" -D "$MYSQL_DATABASE" -e "SELECT DATABASE(), VERSION(), @@character_set_server, @@global.time_zone;"'
Invoke-WebRequest http://localhost:8081 -UseBasicParsing
Invoke-WebRequest http://localhost:8081/openapi.yaml -UseBasicParsing
```

进入容器：

```powershell
docker compose exec backend-dev bash
docker compose exec frontend-dev sh
```

源码绑定到`/workspace/backend`和`/workspace/frontend`，容器内修改将写回本机。Maven、npm和`node_modules`使用独立数据卷，不复制成员本机依赖。

## 应用构建与验证

```powershell
docker compose exec -T frontend-dev npm run build
docker compose exec -T frontend-dev npm audit
Invoke-RestMethod http://localhost:8080/actuator/health
```

REQ-001后端集成测试使用独立MySQL库，详细命令见[REQ-001验证报告](testing/reports/req-001.md#复现命令)。修改后端源码后执行`docker compose restart backend-dev`重新编译启动。更新前端依赖锁时执行`docker compose restart frontend-dev`重新安装。

## 数据、停止与故障处理

```powershell
docker compose logs --tail 100 mysql
docker compose logs --tail 100 api-docs
docker compose stop
docker compose start
docker compose down
```

`docker compose down`移除容器及网络，保留命名卷。删除卷会丢失数据，重置数据库前先确认需要保留的数据并备份。

首次启动时MySQL镜像按环境变量创建数据库和用户；已有数据卷时修改`.env`中的口令或库名不会自动修改数据库内容，需要通过数据库管理操作同步。

端口冲突时修改`.env`对应端口并重新创建容器。依赖连接失败先检查`docker compose ps`和服务日志，后端数据库地址必须使用`mysql`服务名。本机排查记录可按需保留在Git忽略的`docs/development-issues/`，需要共享的原因、方案及实际测试结果由组员手动总结。

## 配置依据

健康检查与依赖按[Compose服务规范](https://docs.docker.com/reference/compose-file/services/)配置。服务健康状态与依赖顺序见[Docker官方启动顺序文档](https://docs.docker.com/compose/how-tos/startup-order/)。
