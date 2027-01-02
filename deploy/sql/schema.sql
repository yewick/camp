-- CAMP schema（M2：台账 + 成本；其余表随里程碑补齐）
CREATE TABLE IF NOT EXISTS cloud_resource (
    id                   BIGINT AUTO_INCREMENT PRIMARY KEY,
    account_id           VARCHAR(64)  NOT NULL,
    provider_resource_id VARCHAR(128) NOT NULL,
    name                 VARCHAR(255) NOT NULL,
    resource_type        VARCHAR(32)  NOT NULL,
    region               VARCHAR(64),
    spec                 VARCHAR(128),
    project              VARCHAR(128),
    environment          VARCHAR(32),
    owner                VARCHAR(128),
    monthly_cost         DECIMAL(12, 2) NOT NULL DEFAULT 0,
    expire_date          DATE,
    tags_json            TEXT,
    status               VARCHAR(32)  NOT NULL DEFAULT 'RUNNING',
    created_at           TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at           TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_account_provider (account_id, provider_resource_id),
    KEY idx_project_type (project, resource_type),
    KEY idx_expire_date (expire_date)
) ENGINE = InnoDB;

-- 独立标签表（M2）：按 (resource_id, tag_key) 唯一，支持按标签筛选与统计
CREATE TABLE IF NOT EXISTS resource_tag (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    resource_id BIGINT       NOT NULL,
    tag_key     VARCHAR(64)  NOT NULL,
    tag_value   VARCHAR(256) NOT NULL,
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_resource_tag (resource_id, tag_key),
    KEY idx_tag_key_value (tag_key, tag_value)
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS cost_record (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    project       VARCHAR(128)   NOT NULL,
    department    VARCHAR(128),
    resource_type VARCHAR(32)    NOT NULL,
    billing_month DATE           NOT NULL,
    amount        DECIMAL(14, 2) NOT NULL,
    KEY idx_month_project (billing_month, project, resource_type)
) ENGINE = InnoDB;
-- M4 成本导入：billing_month 存当月 1 日；Mock 账单已按 项目 × 资源类型 聚合，同月重复导入先删后插覆盖；看板聚合按月 GROUP BY project, resource_type WITH ROLLUP。

-- 工单与流程流水（M5）：type 为 APPLY/PROVISION/RENEW/RELEASE；external_ref 为云侧执行回执单号
CREATE TABLE IF NOT EXISTS lifecycle_ticket (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    type         VARCHAR(16)  NOT NULL DEFAULT 'APPLY',
    applicant    VARCHAR(128) NOT NULL,
    resource_id  VARCHAR(128) NOT NULL,
    reason       VARCHAR(512),
    status       VARCHAR(32)  NOT NULL,
    created_at   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_status (status),
    KEY idx_resource_id (resource_id)
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS ticket_action (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    ticket_id    BIGINT       NOT NULL,
    from_status  VARCHAR(32)  NOT NULL,
    to_status    VARCHAR(32)  NOT NULL,
    operator     VARCHAR(128),
    comment      VARCHAR(512),
    acted_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    external_ref VARCHAR(128),
    KEY idx_ticket (ticket_id)
) ENGINE = InnoDB;
-- 已有库升级（M5）：ALTER TABLE lifecycle_ticket ADD COLUMN type VARCHAR(16) NOT NULL DEFAULT 'APPLY' AFTER id, ADD COLUMN reason VARCHAR(512) AFTER resource_id, ADD KEY idx_status (status), ADD KEY idx_resource_id (resource_id);
-- 已有库升级（M5）：ALTER TABLE ticket_action ADD COLUMN external_ref VARCHAR(128) AFTER acted_at;

-- 闲置规则与记录（M3 使用）
CREATE TABLE IF NOT EXISTS idle_rule (
    id                    BIGINT AUTO_INCREMENT PRIMARY KEY,
    name                  VARCHAR(128) NOT NULL,
    resource_type         VARCHAR(32)  NOT NULL DEFAULT 'ALL',
    consecutive_days      INT          NOT NULL,
    cpu_threshold_percent DECIMAL(5,2) NOT NULL,
    connection_threshold  INT          NOT NULL,
    enabled               TINYINT(1)   NOT NULL DEFAULT 1,
    updated_at            TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS idle_record (
    id                   BIGINT AUTO_INCREMENT PRIMARY KEY,
    account_id           VARCHAR(64)  NOT NULL,
    provider_resource_id VARCHAR(128) NOT NULL,
    resource_name        VARCHAR(255),
    rule_id              BIGINT,
    rule_name            VARCHAR(128),
    metrics_json         TEXT,
    detected_on          DATE         NOT NULL,
    KEY idx_resource (account_id, provider_resource_id),
    KEY idx_detected_on (detected_on)
) ENGINE = InnoDB;
-- 已有库升级（M3）：ALTER TABLE idle_record ADD COLUMN resource_name VARCHAR(255), ADD COLUMN rule_name VARCHAR(128), ADD KEY idx_detected_on (detected_on);

-- 预算与通知（M3/M4 使用）
CREATE TABLE IF NOT EXISTS budget (
    id       BIGINT AUTO_INCREMENT PRIMARY KEY,
    project  VARCHAR(128)   NOT NULL,
    month    DATE           NOT NULL,
    amount   DECIMAL(14, 2) NOT NULL,
    UNIQUE KEY uk_project_month (project, month)
) ENGINE = InnoDB;
-- M4 预算：month 存当月 1 日；超支判定 实际 > 预算 时发布 BudgetExceededEvent（receiver 取 camp.cost.budget-receiver，默认 finance）。

CREATE TABLE IF NOT EXISTS notify_template (
    code    VARCHAR(64) PRIMARY KEY,
    title   VARCHAR(128) NOT NULL,
    body    TEXT         NOT NULL
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS notify_message (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    template_code VARCHAR(64)  NOT NULL,
    receiver      VARCHAR(128) NOT NULL,
    title         VARCHAR(128),
    content       TEXT,
    channel       VARCHAR(16)  NOT NULL DEFAULT 'IN_APP',
    ref_key       VARCHAR(255),
    sent_at       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_receiver (receiver, sent_at),
    KEY idx_ref (template_code, receiver, ref_key, sent_at)
) ENGINE = InnoDB;
-- 已有库升级（M3）：ALTER TABLE notify_message ADD COLUMN channel VARCHAR(16) NOT NULL DEFAULT 'IN_APP' AFTER content;
-- 已有库升级（M3 去重）：ALTER TABLE notify_message ADD COLUMN ref_key VARCHAR(255) AFTER channel, ADD KEY idx_ref (template_code, receiver, ref_key, sent_at);

-- 默认消息模板种子（M3；应用启动时也会补齐缺失的编码，不覆盖已热改的模板）
INSERT IGNORE INTO notify_template (code, title, body) VALUES
    ('IDLE_WARNING', '疑似闲置资源预警', '资源 {resourceName}（{accountId}）连续 {days} 天 CPU/连接数低于阈值，请确认是否仍在使用。'),
    ('BUDGET_EXCEEDED', '预算超支预警', '项目 {project} 在 {month} 的费用 {actual} 已超过预算 {budget}。'),
    ('RESOURCE_EXPIRING', '云资源即将到期', '资源 {resourceName}（{accountId}）将于 {expireDate} 到期，请及时续费或释放。'),
    ('TICKET_APPROVED', '工单审批通过', '您提交的工单 #{ticketId}（{type}，资源 {resourceId}）已由 {operator} 审批通过。{comment}'),
    ('TICKET_REJECTED', '工单被驳回', '您提交的工单 #{ticketId}（{type}，资源 {resourceId}）被 {operator} 驳回。原因：{comment}'),
    ('TICKET_EXECUTED', '工单已执行', '您的工单 #{ticketId}（{type}，资源 {resourceId}）已执行完成：{result}。');
