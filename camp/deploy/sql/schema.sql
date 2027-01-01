-- CAMP initial schema (skeleton; tables extend per milestone)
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
    KEY idx_project_type (project, resource_type)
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
