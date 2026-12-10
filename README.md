# CampusDelivery Station

杭州电子科技大学软件工程课程设计项目。

REQ-001任务分支包含公共应用、账号与权限、基础信息和Docker运行配置。收件、取件、寄件和统计按各模块任务推进，实际进度见[团队任务](docs/management/team.md)。

## 依据与选型

- 技术栈由项目负责人确认：Spring Boot+Vue3+MySQL。技术版本与工程约定见[开发环境](docs/development-environment.md)。
- 项目负责人已确认单驿站双端服务，包含学生、工作人员、管理员三类角色，以及核心收发、拒收与退件、取消寄件和简单统计。范围与第6～17周实施排期见[项目计划书](docs/management/plans/project-plan.md)。成员模块主责统一见[团队分工表](docs/management/team.md)，已确认的业务规则见[业务决策记录](docs/management/decisions.md)及[共享数据定义](docs/requirements/data-analysis/shared-data-dictionary.md)。具体字段、状态和业务接口在需求与设计阶段确认。

取件流程为：学生登录查询本人包裹，到站后自助输入取件码和收件手机号后四位；系统结合当前业务条件核验，通过后确认取件并出库，无需先提交取件申请。核验失败或包裹已取件时不能完成出库；提交拒收后暂停取件，允许撤回并恢复待取后才能重新取件。工作人员负责收件入库与退件，不执行取件核验或确认。完整规则见[ADR-005](docs/management/decisions.md#adr-005跨文档分工统一与自助取件确认)。

## 项目目录

```text
backend/             Spring Boot后端目录
frontend/            Vue3前端目录
database/            数据库设计、迁移与种子数据目录
tests/               跨模块集成与端到端测试目录
infra/docker/        前后端开发工具镜像配置
docs/                需求、设计、测试、项目管理与协作记录
.github/             Issue和PR模板
compose.yaml         统一开发环境
AGENTS.md            开发代理自动读取入口及完整开发执行规范
```

完整分层与目录用途见[项目结构](docs/architecture.md)。Git不跟踪空目录，因此叶子目录使用空的`.gitkeep`保留结构。

## 开始协作

1. 阅读[团队协作规范](docs/collaboration.md)、[分析、设计与开发协作规范](docs/standards.md)、[接口规范](docs/api/README.md)和[AGENTS.md](AGENTS.md)。
2. 查看[课程交付要求](docs/course-requirements.md)、[项目任务流程与计划](docs/management/plans/project-plan.md)和[项目验收清单](docs/acceptance/README.md)，在[团队分工表](docs/management/team.md)登记负责人及排期。
3. 安装Docker Desktop并启用Linux容器及Compose。复制`.env.example`后按[开发环境](docs/development-environment.md#首次启动)填写本机首个管理员配置，再启动应用。

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
docker compose config --quiet
docker compose up -d --build
docker compose ps
```

默认从[校园驿站](http://localhost:5173)登录，后端位于[本机8080端口](http://localhost:8080/actuator/health)，接口文档位于[Swagger UI](http://localhost:8081)。MySQL默认映射到本机3306端口，端口可在`.env`调整。联调证据和隔离测试命令见[REQ-001验证报告](docs/testing/reports/req-001.md)。

## 关键文档

| 内容 | 文件 |
| --- | --- |
| 课程各阶段提交物、格式与最低要求 | [课程交付要求](docs/course-requirements.md) |
| 全过程任务分解、依赖与阶段完成条件 | [项目任务流程与计划](docs/management/plans/project-plan.md) |
| 已确认范围、人员分工与第6～17周排期的正式计划书 | [项目计划书DOCX](docs/management/plans/校园快递收发系统项目计划书.docx) |
| 真实成员、任务负责人、进度与排期 | [团队分工与任务登记](docs/management/team.md) |
| 最终材料、系统演示及11周周报核对 | [项目验收清单](docs/acceptance/README.md) |
| 团队分工、分支和评审流程 | [团队协作规范](docs/collaboration.md) |
| 各阶段交接、定义维护位置、编号追踪与编码联调 | [全过程协作规范](docs/standards.md) |
| 数据项含义、格式、约束与汇总检查 | [数据分析规范](docs/requirements/data-analysis/README.md) |
| 跨模块字段、字典、状态、统计口径及映射登记 | [共享数据定义登记](docs/requirements/data-analysis/shared-data-dictionary.md) |
| 功能分解、权限、输入输出与验收条件 | [功能分析规范](docs/requirements/function-analysis/README.md) |
| 逐功能原型、页面状态与交互一致性 | [原型规范](docs/requirements/prototypes/README.md) |
| 系统模块边界、公共依赖与设计交接 | [系统设计规范](docs/design/architecture/README.md) |
| 程序逻辑、失败分支、事务与并发设计 | [详细设计规范](docs/design/detail/README.md) |
| 接口命名、请求响应、分页、错误码 | [接口规范](docs/api/README.md) |
| 前端字体搭配、全局样式与字体验收 | [前端设计规范](docs/design/frontend-design.md) |
| 后端分层、接口实现、权限、事务与验证 | [后端设计与开发规范](docs/design/backend-design.md) |
| 数据建模、字段约束、索引、迁移与验证 | [数据库设计与开发规范](docs/design/database-design.md) |
| 可供工具读取的公共接口契约 | [OpenAPI](docs/api/openapi.yaml) |
| 开发问题总结参考 | [可选问题记录模板](docs/templates/issue-template.md)，本地记录不纳入Git跟踪，由组员手动总结 |
| 本次初始化验证结果 | [验证报告](docs/testing/bootstrap-verification.md) |
| 工程选型及变更记录 | [决策记录](docs/management/decisions.md) |


