# CAMP — 云资产管理平台（Cloud Asset Management Platform）

云资源台账与成本治理：按账号/项目/环境登记 ECS、RDS、OSS、SLB，识别闲置资源，归集月度成本并超支预警，以工单驱动资源生命周期。云厂商 API 用 Mock 适配器替代，不依赖真实云账号。

## 目录结构

```
.
├── pom.xml                  # 父 POM（JDK 21 / Spring Boot 3.4 / MyBatis）
├── camp-shared/             # 共享内核：Money、DomainEvent、CloudProviderPort、NotifyPort
├── camp-resource/           # ① 云资源台账（CloudResource 聚合、资源状态机、M2 已实现）
├── camp-idle/               # ② 闲置识别（可配置阈值规则引擎）
├── camp-cost/               # ③ 成本归集（预算、聚合 SQL、看板）
├── camp-ticket/             # ④ 生命周期工单（状态机 + 流水）
├── camp-notification/       # 通知支撑子域（模板 + 发送端口）
├── camp-bootstrap/          # 启动装配：Mock 云厂商适配器、定时任务、ArchUnit 测试
├── deploy/
│   ├── docker-compose.yml   # MySQL 8.4 + Redis 7
│   └── sql/schema.sql       # 建表脚本
└── docs/                    # openapi.yaml / architecture.md / prd.md / TODO.md
```

## 快速开始

前置：JDK 21、Maven 3.9、Docker。

```bash
# 1. 启动中间件（MySQL 3306 + Redis 6379，首次启动自动执行 schema.sql）
docker compose -f deploy/docker-compose.yml up -d

# 2. 编译 / 测试
mvn -q -DskipTests compile
mvn test

# 3. 启动应用（http://localhost:8080，健康检查 /actuator/health）
mvn -pl camp-bootstrap -am spring-boot:run
```

## 六边形架构速览

每个业务模块内统一三层，依赖只能向内（`camp-bootstrap` 中的 `HexagonalArchitectureTest` 用 ArchUnit 守护）：

```
infrastructure（适配器：web Controller、MyBatis Mapper、Repository 实现）
        │ 实现端口
        ▼
application（应用服务：用例编排、事务；port/ 定义出站端口）
        │
        ▼
domain（聚合根、值对象、领域服务、仓储接口 —— 无 Spring 依赖）
```

跨上下文通过 `camp-shared` 的端口（`CloudProviderPort`、`NotifyPort`）与进程内领域事件协作，由 `camp-bootstrap` 装配。

## 已可用接口（M2）

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/resources?accountId=&project=&environment=&type=&status=&tagKey=&tagValue=&keyword=&page=&size=` | 多维筛选 + 分页 |
| GET | `/api/resources/{id}` | 资源详情 |
| POST | `/api/resources` | 手工登记（唯一键 accountId+providerResourceId 幂等） |
| PUT | `/api/resources/{id}` | 编辑负责人/项目/环境/标签/规格 |
| DELETE | `/api/resources/{id}` | 删除 |
| POST | `/api/resources/sync/{accountId}` | 手动触发单账号同步（Redis 幂等锁） |
| POST | `/api/resources/{id}/status` | 资源状态流转 `{"target":"SUSPECTED_IDLE"}` |
| POST | `/api/resources/{id}/tags` | 给资源打标签 `{"key":"env","value":"prod"}`（同 key 覆盖） |
| DELETE | `/api/resources/{id}/tags/{key}` | 移除标签（幂等） |
| GET | `/api/resources/tags/stats` | 标签统计：key → 出现次数 |
| GET | `/api/resources/tags/stats-by-value` | 标签统计：key → value → 次数 |
| POST | `/api/resources/remind-expiring` | 触发临期（30 天）到期提醒 |
| GET | `/api/cost/board?month=YYYY-MM` | 成本看板聚合（项目×类型×月份） |
| GET | `/api/tickets?status=&type=&applicant=&resourceId=` | 工单列表（按状态/类型/申请人/资源筛选） |
| GET | `/api/tickets/{id}` | 工单详情（含 申请→审批→开通→续费/释放 时间线） |
| POST | `/api/tickets` | 申请工单 `{"type":"RELEASE","applicant":"zhangwei","resourceId":"i-0a1b2c3d","reason":"业务下线"}`，type 缺省 APPLY |
| PUT | `/api/tickets/{id}` | 编辑工单原因（仅申请中） |
| DELETE | `/api/tickets/{id}` | 删除工单（仅驳回的工单） |
| POST | `/api/tickets/{id}/approve` · `/reject` | 审批通过 / 驳回（幂等；通过后发布 `TicketApprovedEvent`） |
| POST | `/api/tickets/{id}/execute` | 执行工单：调用 Mock 云 API 开通/续费/释放并联动资源状态（幂等） |

定时任务：`02:00` 全账号同步、`09:00` 到期提醒（`camp-bootstrap/schedule/ResourceSyncJob`）。

示例数据在 `MockCloudProviderAdapter`：`acc-prod-01`、`acc-finance-02` 两个账号各有 ECS/RDS/OSS/SLB 资源。

## 文档

- `docs/openapi.yaml` — OpenAPI 3.0 接口文档（可导入 Apifox / Swagger UI 等工具）
- `docs/architecture.md` — DDD 六边形架构设计
- `docs/prd.md` — 产品需求清单（含中间件与技术点）
- `docs/TODO.md` — 待做清单（随里程碑更新）

## 常用命令

```bash
mvn -q -DskipTests compile                              # 全模块编译
mvn test                                                # 单元测试 + ArchUnit 架构测试
mvn -pl camp-bootstrap -am spring-boot:run              # 启动应用
docker compose -f deploy/docker-compose.yml up -d       # 启动 MySQL + Redis
docker compose -f deploy/docker-compose.yml down        # 停止中间件
```

## Git 约定

- 每次修改从 `main` 拉 `MMDD-简要英文说明` 分支，审核后合入 `main` 再推送。
- 详情见仓库根目录（本地）的 `CLAUDE.md`。
