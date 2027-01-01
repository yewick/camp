# CAMP — 云资产管理平台（Cloud Asset Management Platform）

云资源台账与成本治理系统：按账号/项目/环境登记 ECS、RDS、OSS、SLB 等云资源，识别闲置资源，归集月度成本并预警，以工单驱动资源的申请、审批、开通、续费与释放。云厂商 API 以 Mock 适配器替代，不依赖真实云账号。

## Git 工作流（必须遵守）

1. **Claude 不得作为 co-author**：任何 commit message、PR 描述中都不附加 `Co-Authored-By` 或其他归属/署名行。
2. **每次修改/调整都从 `main` 拉新分支**，分支命名 `MMDD-简要英文说明`，`MMDD` 为当天日期，例如 `0101-init-camp-skeleton`、`0103-idle-rule-engine`。
3. **分支上只改文件，不 commit、不 push**：修改完成后停下，由用户人工审核并手动提交。
4. **只有用户明确要求推送远程时**，才把对应分支合入 `main`（`git checkout main && git merge --no-ff <branch>`）并把 `main` 推送远程；不推送特性分支本身。合并前如工作区有未提交内容，先向用户确认由谁提交。

## 技术栈

- JDK 21、Maven 3.9、Spring Boot 3.3（模块化单体）
- MySQL 8（多维聚合 SQL）、Redis 7（缓存/幂等键/分布式锁）、Docker Compose
- 持久化 MyBatis；测试 JUnit 5 + ArchUnit

## 模块结构

| 模块 | 限界上下文 | 说明 |
|---|---|---|
| `camp-shared` | 共享内核 | `Money`、`DomainEvent`、跨上下文端口 `CloudProviderPort` 等 |
| `camp-resource` | ① 云资源台账 | `CloudResource` 聚合、资源状态机、幂等入库 |
| `camp-idle` | ② 闲置识别 | 规则引擎（阈值可配置）、闲置记录 |
| `camp-cost` | ③ 成本归集 | 预算、成本记录、聚合查询、超支预警 |
| `camp-ticket` | ④ 生命周期工单 | 工单状态机与流程流水 |
| `camp-notification` | 通知（支撑子域） | 消息模板、发送渠道端口 |
| `camp-bootstrap` | 启动装配 | 入口、Mock 云厂商适配器、定时任务、REST、架构测试 |

依赖规则：业务模块只依赖 `camp-shared`；跨上下文通过端口接口或进程内领域事件协作，由 `camp-bootstrap` 装配。每个业务模块内分层为 `domain` → `application` → `infrastructure`，`domain` 不依赖框架与其他层，`application` 不依赖 `infrastructure`（ArchUnit 测试守护）。

## 常用命令

```bash
mvn -q -DskipTests compile       # 全模块编译
mvn test                         # 单元测试 + 架构测试
docker compose -f deploy/docker-compose.yml up -d   # 启动 MySQL + Redis
mvn -pl camp-bootstrap -am spring-boot:run          # 启动应用
```

## 文档

- `docs/architecture.md` — DDD 六边形架构设计
- `docs/prd.md` — 产品需求清单（含中间件与技术点）
