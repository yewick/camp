# CAMP — 云资产管理平台（Cloud Asset Management Platform）

云资源台账与成本治理系统：按账号/项目/环境登记 ECS、RDS、OSS、SLB 等云资源，用可配置阈值的规则引擎识别闲置资源并主动通知，按月归集成本、对比预算并超支预警，以工单驱动资源的申请、审批、开通、续费与释放。

云厂商 API（资源列表、开通/续费/释放、监控指标、月度账单）全部由 `camp-bootstrap` 中的 Mock 适配器替代，不依赖真实云账号。

| 能力 | 状态 |
|---|---|
| ① 云资源台账：多维筛选、标签、状态机、多账号同步幂等、到期提醒 | ✅ M2 |
| ② 闲置识别：规则热改、定时判定、闲置记录、预警通知（含去重/复催） | ✅ M3 |
| ③ 成本归集：账单导入、预算 CRUD、超支预警、看板 ROLLUP 聚合 / 趋势 / 预算达成率 | ✅ M4 |
| ④ 生命周期工单：类型/CRUD/时间线、审批、Mock 执行、资源状态联动、幂等 | ✅ M5 |
| 接口文档：OpenAPI 3.0（全部 44 个业务接口 + health） | ✅ |

## 技术栈

- **JDK 21**、**Maven 3.9**、**Spring Boot 3.4.3**（模块化单体）
- **MyBatis** 持久化（动态 SQL、`GROUP BY ... WITH ROLLUP` 多维聚合）
- **MySQL 8.4**（主存储）、**Redis 7**（同步/任务/工单操作幂等键）
- **JUnit 5 + ArchUnit**（单元测试 + 架构约束守护，共 100 个测试）
- 日志：SLF4J + Logback（控制台 + `docs/logs/yyyy/MM/dd/camp-yyyy-MM-dd-NN.log`，单文件 10MB 分卷）
- 无 Lombok；`domain` 层不依赖 Spring

## 目录结构

```
.
├── pom.xml                    # 父 POM（依赖管理与聚合）
├── camp-shared/               # 共享内核：Money、DomainEvent、跨上下文端口（CloudProviderPort / NotifyPort / ResourceStatusPort / ResourceLifecyclePort ...）
├── camp-resource/             # ① 云资源台账：CloudResource 聚合、ResourceStatus 状态机、标签、同步、到期提醒
├── camp-idle/                 # ② 闲置识别：IdleRule 规则引擎、IdleRecord、判定任务编排
├── camp-cost/                 # ③ 成本归集：CostRecord、Budget、ROLLUP 看板、超支判定
├── camp-ticket/               # ④ 生命周期工单：LifecycleTicket 聚合、TicketStatus 状态机、流水时间线
├── camp-notification/         # 通知（支撑子域）：模板渲染、站内信/邮件 Mock 渠道
├── camp-bootstrap/            # 启动装配：CampApplication、Mock 云厂商适配器、定时任务、REST 全局异常处理、ArchUnit 测试
├── deploy/
│   ├── docker-compose.yml     # MySQL 8.4 + Redis 7
│   └── sql/schema.sql         # 建表脚本（首次启动自动执行）
└── docs/                      # openapi.yaml（入库）；architecture.md / prd.md / TODO.md 等本地文档
```

## 快速开始

前置：JDK 21、Maven 3.9、Docker。

```bash
# 1. 启动中间件（MySQL 3306 用户/密码 camp/camp、库 camp；Redis 6379）
docker compose -f deploy/docker-compose.yml up -d

# 2. 编译与测试
mvn -q -DskipTests compile
mvn test

# 3. 启动应用（http://localhost:8080，健康检查 GET /actuator/health）
mvn -pl camp-bootstrap -am spring-boot:run
```

> **已有库升级**：`schema.sql` 只会对第一次创建的数据卷执行。如果 `camp-mysql` 是旧版本建的表，需要手工执行 `deploy/sql/schema.sql` 中注释的 `-- 已有库升级（M3/M4/M5）` 对应 ALTER 语句，或 `docker compose -f deploy/docker-compose.yml down -v` 后重新初始化。

### 示例数据

`MockCloudProviderAdapter` 内置两个账号的演示数据集（含归属字段）：

| 账号 | 资源 | 类型 | 月费 | 说明 |
|---|---|---|---|---|
| acc-prod-01 | i-0a1b2c3d `order-service-ecs` | ECS | 680.00 | 12 天后到期；负载正常 |
| acc-prod-01 | rm-0x9y8z7 `order-mysql` | RDS | 1450.00 | 负载正常 |
| acc-finance-02 | oss-fin-01 `settlement-reports` | OSS | 210.00 | `MockIdleMetricsAdapter` 中连续低负载 → 命中闲置 |
| acc-finance-02 | lb-0k2j1h `finance-slb` | SLB | 320.00 | 25 天后到期；连续低负载 → 命中闲置 |

- `MockIdleMetricsAdapter` 按 `providerResourceId` 返回确定性指标（以日期为种子做 ±20% 扰动），低负载集合即上面两条 OSS/SLB。
- `MockBillingAdapter` 按台账（不含已释放）的月费聚合出「项目 × 资源类型」账单，未归属项目归入「未分配」，无随机性。
- `MockCloudProviderAdapter.executeResourceLifecycle` 为开通/续费/释放返回 `MOCK-{ACTION}-{8位随机}` 回执。

## 架构

### 限界上下文

```mermaid
flowchart LR
    Cloud[(云厂商 API<br/>Mock 适配器)] -->|ACL 防腐层| R[资源台账<br/>resource]
    R -->|资源/状态| I[闲置识别<br/>idle]
    R -->|资源与标签维度| C[成本归集<br/>cost]
    T[生命周期工单<br/>ticket] -->|开通/续费/释放| Cloud
    T -->|资源状态联动| R
    I -->|IdleDetectedEvent| N[通知<br/>notification]
    C -->|BudgetExceededEvent| N
    T -->|TicketApprovedEvent / TicketStatusChangedEvent| N
```

### 六边形分层与依赖规则

每个业务模块内部三层，依赖只能向内，由 `camp-bootstrap` 的 `HexagonalArchitectureTest`（ArchUnit）守护：

```
infrastructure（web Controller、MyBatis Mapper、Repository 实现、Redis 幂等适配器）
        │ 实现端口
        ▼
application（应用服务：用例编排、事务；port/ 出站端口）
        │
        ▼
domain（聚合根、值对象、领域服务、仓储接口 —— 纯 Java，无 Spring 依赖）
```

- 业务模块之间不互相依赖，只依赖 `camp-shared` 的端口与领域事件，由 `camp-bootstrap` 装配。
- 跨上下文端口：`CloudProviderPort`（云侧动作 + 回执）、`NotifyPort`（模板渲染发送）、`ResourceStatusPort`（闲置判定遍历/回写疑似闲置）、`ResourceLifecyclePort`（工单联动资源状态/续费）、`IdleMetricsPort`、`BillingPort`。
- 进程内领域事件（Spring `ApplicationEventPublisher`）：`IdleDetectedEvent`、`BudgetExceededEvent`、`TicketApprovedEvent`、`TicketStatusChangedEvent`。

### 状态机

**资源状态机**（`ResourceStatus`）

```
RUNNING ──▶ SUSPECTED_IDLE ──▶ PENDING_CONFIRM ──▶ RELEASED
   │              │  ▲              │
   │              │  └── RUNNING ◀──┘（确认仍在使用）
   └──────────────┴──────────────────▶ RELEASED（审批驱动的释放）
```

- 常规流转由 `transitTo` 按转移表校验；工单审批通过（RENEW/RELEASE 类）与执行释放走 `applyApprovalTransit`（审批依据充足，允许从 RUNNING 直接进入 PENDING_CONFIRM / RELEASED，已释放不可再流转）。

**工单状态机**（`TicketStatus`）

```
APPLYING ──▶ APPROVED ──(执行)──▶ PROVISIONED / RENEWED / RELEASED（由工单类型决定）
   └──────▶ REJECTED（终态，可删除）
PROVISIONED ──▶ RENEWED ──▶ RELEASED
```

## 功能与接口

完整请求/响应 schema、错误响应与示例见 [`docs/openapi.yaml`](docs/openapi.yaml)（OpenAPI 3.0，可导入 Apifox / Swagger UI）。错误统一为 `ProblemDetail`：不存在 → 404，状态机冲突/参数非法 → 400，未预期异常 → 500。

### ① 云资源台账 `/api/resources`

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/resources?accountId=&project=&environment=&type=&status=&tagKey=&tagValue=&keyword=&page=&size=` | 多维筛选 + 分页（标签走独立表 `resource_tag` 的 EXISTS 精确匹配） |
| GET | `/api/resources/{id}` | 资源详情 |
| POST | `/api/resources` | 手工登记（`accountId + providerResourceId` 唯一键幂等：已存在则刷新） |
| PUT | `/api/resources/{id}` | 编辑负责人 / 项目 / 环境 / 标签 / 规格 / 月费 / 到期日 |
| DELETE | `/api/resources/{id}` | 删除（连带清空标签） |
| POST | `/api/resources/sync/{accountId}` | 手动触发单账号同步（Redis 锁 `camp:sync:{accountId}`） |
| POST | `/api/resources/{id}/status` | 状态流转 `{"target":"SUSPECTED_IDLE"}` |
| POST | `/api/resources/{id}/tags` | 打标 `{"key":"env","value":"prod"}`（同 key 覆盖） |
| DELETE | `/api/resources/{id}/tags/{key}` | 去标（幂等） |
| GET | `/api/resources/tags/stats` · `/tags/stats-by-value` | 标签统计：key → 次数 / key → value → 次数 |
| POST | `/api/resources/remind-expiring` | 触发临期（30 天内）到期提醒（模板 `RESOURCE_EXPIRING`） |

### ② 闲置识别 `/api/idle`

| 方法 | 路径 | 说明 |
|---|---|---|
| GET / POST | `/api/idle/rules` | 规则列表 / 新建（`consecutiveDays`、`cpuThresholdPercent`、`connectionThreshold`，`resourceType` 缺省适用全部） |
| GET / PUT / DELETE | `/api/idle/rules/{id}` | 详情 / 修改 / 删除（阈值热改，下一轮判定即生效） |
| POST | `/api/idle/rules/{id}/enable` · `/disable` | 启停 |
| GET | `/api/idle/records?accountId=&providerResourceId=&detectedOn=` | 闲置记录（含命中规则与指标快照 `metrics_json`） |
| GET | `/api/idle/records/{id}` | 闲置记录详情 |
| POST | `/api/idle/run` | 手动触发一轮判定（Redis 锁 `camp:idle:detect`） |

判定流程：读启用规则 → 遍历活跃资源 → 拉指标（`IdleMetricsPort` Mock）→ 规则引擎 → 落 `idle_record` → 资源标记 `SUSPECTED_IDLE` → 发布 `IdleDetectedEvent`。

### ③ 成本与看板 `/api/cost`

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/cost/import?month=YYYY-MM` | 手动导入月度账单（缺省上月；同月覆盖；Redis 锁 `camp:cost:import:{month}`；导入后立即做超支判定） |
| GET | `/api/cost/board?month=&project=&resourceType=&includeRollup=true` | 看板聚合（`GROUPING()` + ROLLUP：项目 × 类型明细 + 小计/总计行） |
| GET | `/api/cost/trend?from=&to=&project=&resourceType=` | 按月趋势（缺省近 6 个月） |
| GET | `/api/cost/budget-usage?month=&project=` | 预算达成率（实际 / 预算，4 位小数） |
| GET / POST | `/api/cost/budgets` | 预算列表（可按月筛）/ 新建（`project + month` 唯一） |
| GET / PUT / DELETE | `/api/cost/budgets/{id}` | 详情 / 修改（项目不可变）/ 删除 |
| POST | `/api/cost/budgets/check?month=` | 手动复核某月超支（缺省当月；超支发布 `BudgetExceededEvent`，通知侧按 `project:month` 去重） |

### ④ 生命周期工单 `/api/tickets`

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/tickets?status=&type=&applicant=&resourceId=` | 工单列表（id 倒序） |
| GET | `/api/tickets/{id}` | 工单详情：含 申请 → 审批 → 开通 → 续费/释放 时间线（`TimelineNode`） |
| POST | `/api/tickets` | 申请 `{"type":"RELEASE","applicant":"zhangwei","resourceId":"i-0a1b2c3d","reason":"业务下线"}`，`type` 取 `APPLY/PROVISION/RENEW/RELEASE`，缺省 APPLY |
| PUT | `/api/tickets/{id}` | 编辑原因（仅 APPLYING；类型不可改） |
| DELETE | `/api/tickets/{id}` | 删除（仅 REJECTED 可删） |
| POST | `/api/tickets/{id}/approve` · `/reject` | 审批通过 / 驳回（幂等；通过发布 `TicketApprovedEvent`，驳回发布 `TicketStatusChangedEvent`） |
| POST | `/api/tickets/{id}/execute` | 执行：调用 Mock 云 API 开通/续费/释放，回执写入流水 `externalRef`，并联动资源（幂等） |

联动规则：RENEW/RELEASE 类工单审批通过 → 资源进入 `PENDING_CONFIRM`；执行时 APPLY/PROVISION → `PROVISIONED`、RENEW → `RENEWED` 且到期日顺延 12 个月、RELEASE → 资源置 `RELEASED`。

### 通知 `/api/notifications`

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/notifications?receiver=` | 通知消息列表（`IN_APP` 站内信 / `MAIL` 邮件 Mock；接收人含 `@` 时双渠道） |
| GET | `/api/notifications/templates` | 模板列表（启动时补齐缺失默认模板，不覆盖已热改的） |
| PUT / DELETE | `/api/notifications/templates/{code}` | 保存热改 / 删除模板（`{name}` 占位符） |

内置模板：`IDLE_WARNING`、`BUDGET_EXCEEDED`、`RESOURCE_EXPIRING`、`TICKET_APPROVED`、`TICKET_REJECTED`、`TICKET_EXECUTED`。

## 定时任务

| 时间（cron） | 任务 | 说明 |
|---|---|---|
| 每日 `02:00` | `ResourceSyncJob` | 同步 `acc-prod-01`、`acc-finance-02` 全部账号资源（逐账号 Redis 锁） |
| 每日 `09:00` | `ResourceSyncJob` | 临期 30 天资源到期提醒 |
| 每日 `02:30` | `IdleDetectionJob` | 闲置判定一轮（Redis 锁 `camp:idle:detect`） |
| 每月 1 日 `01:10` | `CostImportJob` | 导入上个自然月账单并做超支判定 |
| 每日 `01:30` | `BudgetCheckJob` | 复核当月预算超支（覆盖补录/调整预算场景） |

应用启动时 `TemplateSeedRunner` 还会补齐缺失的通知模板。

## 关键机制

| 机制 | 落点 |
|---|---|
| 同步幂等入库 | `ResourceSyncAppService`：`(accountId, providerResourceId)` 唯一键 upsert + Redis `SETNX` 锁 |
| 闲置规则引擎 | `IdleDetectionService`；规则落库 `idle_rule`，每轮读库热生效 |
| 预警去重 | `IdleWarningPolicy` + `notify_message.ref_key`：新进入疑似闲置才提醒，持续闲置不重发；超过 `camp.notification.idle-recheck-days`（默认 7 天）复催一次（`<=0` 关闭）；恢复后再次闲置视为新事件。超支预警按 `project:month` 去重，工单通知按 `ticketId:节点` 去重 |
| 多维聚合 | `CostAggQueryMapper.xml`：`GROUP BY project, resource_type WITH ROLLUP` + `GROUPING()` 识别小计/总计行 |
| 工单幂等 | `RedisTicketIdempotencyAdapter`：`camp:ticket:{id}:{approve\|reject\|execute}` SETNX 占位 + JSON 结果缓存（24h），重复提交返回首次结果、不重复调云 API 与写流水 |
| 统一错误 | `GlobalExceptionHandler` + `ProblemDetail`（404 / 400 / 500） |
| 日志 | SLF4J（业务模块）+ Logback（`camp-bootstrap` 统一配置）；写操作 INFO、读操作 DEBUG、业务异常 WARN、未预期异常 ERROR 带堆栈；文件落 `docs/logs/yyyy/MM/dd/` |

## 配置

`camp-bootstrap/src/main/resources/application.yml`：

| 配置 | 默认 | 说明 |
|---|---|---|
| `spring.datasource.url` | `jdbc:mysql://localhost:3306/camp` | 用户/密码 `camp/camp` |
| `spring.data.redis.host/port` | `localhost:6379` | 幂等键 / 分布式锁 |
| `server.port` | `8080` | |
| `camp.notification.idle-recheck-days` | `7` | 闲置预警复催间隔（天），`<=0` 不复催 |
| `camp.cost.budget-receiver` | `finance` | 超支预警接收人（含 `@` 额外走邮件 Mock） |
| `management.endpoints.web.exposure.include` | `health,info` | Actuator 暴露端点 |

## 测试

```bash
mvn test                                    # 全部模块（100 个测试）
mvn test -pl camp-bootstrap -am             # 含 ArchUnit 架构约束
```

覆盖：资源/工单状态机、闲置规则引擎与判定编排、成本导入/超支判定/看板、工单应用服务（幂等/执行/时间线）、资源联动、通知去重与工单通知、Mock 适配器、全局异常处理、六边形架构约束。

## 文档

- [`docs/openapi.yaml`](docs/openapi.yaml) — OpenAPI 3.0 接口文档（随仓库分发，可导入 Apifox / Swagger UI）
- `docs/architecture.md` — DDD 六边形架构设计（本地文档，未入库）
- `docs/prd.md` — 产品需求清单（本地文档，未入库）
- `docs/TODO.md` — 待做清单与里程碑记录（本地文档，未入库）

## 常用命令

```bash
mvn -q -DskipTests compile                              # 全模块编译
mvn test                                                # 单元测试 + ArchUnit 架构测试
mvn -pl camp-bootstrap -am spring-boot:run              # 启动应用
docker compose -f deploy/docker-compose.yml up -d       # 启动 MySQL + Redis
docker compose -f deploy/docker-compose.yml down        # 停止中间件
docker compose -f deploy/docker-compose.yml down -v     # 停止并清空数据卷（重新初始化表结构）
```

## 待做 / 已知限制

- 数据库迁移尚未引入 Flyway/Liquibase，表结构靠 `schema.sql` + 手工 ALTER。
- 全上下文装配冒烟测试与 Testcontainers MySQL 集成测试待补（当前无 Spring 上下文测试）。
- 旧版工单的 `resource_id` 可能是数字台账 id 而非 `providerResourceId`，执行联动资源时匹配不到（仅告警日志，不报错）。
