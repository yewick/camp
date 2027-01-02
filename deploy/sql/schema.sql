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

-- 工单与流程流水（M5 使用，先建表）
CREATE TABLE IF NOT EXISTS lifecycle_ticket (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    applicant   VARCHAR(128) NOT NULL,
    resource_id VARCHAR(128) NOT NULL,
    status      VARCHAR(32)  NOT NULL,
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE = InnoDB;

CREATE TABLE IF NOT EXISTS ticket_action (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    ticket_id   BIGINT       NOT NULL,
    from_status VARCHAR(32)  NOT NULL,
    to_status   VARCHAR(32)  NOT NULL,
    operator    VARCHAR(128),
    comment     VARCHAR(512),
    acted_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_ticket (ticket_id)
) ENGINE = InnoDB;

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
    rule_id              BIGINT,
    metrics_json         TEXT,
    detected_on          DATE         NOT NULL,
    KEY idx_resource (account_id, provider_resource_id)
) ENGINE = InnoDB;

-- 预算与通知（M3/M4 使用）
CREATE TABLE IF NOT EXISTS budget (
    id       BIGINT AUTO_INCREMENT PRIMARY KEY,
    project  VARCHAR(128)   NOT NULL,
    month    DATE           NOT NULL,
    amount   DECIMAL(14, 2) NOT NULL,
    UNIQUE KEY uk_project_month (project, month)
) ENGINE = InnoDB;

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
    sent_at       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_receiver (receiver, sent_at)
) ENGINE = InnoDB;
