-- PM tables only; JSON lists remain varchar for Jackson3TypeHandler.
BEGIN;

CREATE SEQUENCE IF NOT EXISTS pms_project_seq;
CREATE TABLE IF NOT EXISTS pms_project (
    id bigint NOT NULL DEFAULT nextval('pms_project_seq') PRIMARY KEY,
    name varchar(50) NOT NULL,
    status int NOT NULL DEFAULT 1,
    type int NOT NULL,
    level int NOT NULL,
    description text,
    open_status boolean NOT NULL DEFAULT TRUE,
    icon varchar(255),
    sort int,
    start_time timestamp,
    end_time timestamp,
    archive_time timestamp,
    recycle_time timestamp,
    access_time timestamp,
    creator varchar(64) DEFAULT '',
    create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    tenant_id bigint NOT NULL DEFAULT 0
);

CREATE SEQUENCE IF NOT EXISTS pms_project_template_seq;
CREATE TABLE IF NOT EXISTS pms_project_template (
    id bigint NOT NULL DEFAULT nextval('pms_project_template_seq') PRIMARY KEY,
    name varchar(100) NOT NULL,
    description varchar(500),
    project_type int NOT NULL,
    status smallint NOT NULL DEFAULT 0,
    sort int NOT NULL DEFAULT 0,
    item_types varchar(5000) NOT NULL,
    statuses varchar(10000) NOT NULL,
    boards varchar(10000) NOT NULL,
    creator varchar(64) DEFAULT '',
    create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    tenant_id bigint NOT NULL DEFAULT 0
);

CREATE SEQUENCE IF NOT EXISTS pms_project_member_seq;
CREATE TABLE IF NOT EXISTS pms_project_member (
    id bigint NOT NULL DEFAULT nextval('pms_project_member_seq') PRIMARY KEY,
    project_id bigint NOT NULL,
    user_id bigint NOT NULL,
    level smallint NOT NULL,
    creator varchar(64) DEFAULT '',
    create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    tenant_id bigint NOT NULL DEFAULT 0
);

CREATE SEQUENCE IF NOT EXISTS pms_project_group_seq;
CREATE TABLE IF NOT EXISTS pms_project_group (
    id bigint NOT NULL DEFAULT nextval('pms_project_group_seq') PRIMARY KEY,
    user_id bigint NOT NULL,
    name varchar(100) NOT NULL,
    sort int NOT NULL DEFAULT 0,
    type smallint NOT NULL DEFAULT 3,
    creator varchar(64) DEFAULT '',
    create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    tenant_id bigint NOT NULL DEFAULT 0
);

CREATE SEQUENCE IF NOT EXISTS pms_project_group_relation_seq;
CREATE TABLE IF NOT EXISTS pms_project_group_relation (
    id bigint NOT NULL DEFAULT nextval('pms_project_group_relation_seq') PRIMARY KEY,
    user_id bigint NOT NULL,
    group_id bigint NOT NULL,
    project_id bigint NOT NULL,
    sort int NOT NULL DEFAULT 0,
    creator varchar(64) DEFAULT '',
    create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    tenant_id bigint NOT NULL DEFAULT 0
);

CREATE SEQUENCE IF NOT EXISTS pms_project_favorite_seq;
CREATE TABLE IF NOT EXISTS pms_project_favorite (
    id bigint NOT NULL DEFAULT nextval('pms_project_favorite_seq') PRIMARY KEY,
    project_id bigint NOT NULL,
    user_id bigint NOT NULL,
    creator varchar(64) DEFAULT '',
    create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    tenant_id bigint NOT NULL DEFAULT 0
);

CREATE SEQUENCE IF NOT EXISTS pms_project_announcement_seq;
CREATE TABLE IF NOT EXISTS pms_project_announcement (
    id bigint NOT NULL DEFAULT nextval('pms_project_announcement_seq') PRIMARY KEY,
    project_id bigint NOT NULL,
    content text NOT NULL,
    file_urls varchar(5000),
    creator varchar(64) DEFAULT '',
    create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    tenant_id bigint NOT NULL DEFAULT 0
);

CREATE SEQUENCE IF NOT EXISTS pms_iteration_seq;
CREATE TABLE IF NOT EXISTS pms_iteration (
    id bigint NOT NULL DEFAULT nextval('pms_iteration_seq') PRIMARY KEY,
    project_id bigint NOT NULL,
    name varchar(100) NOT NULL,
    owner_user_id bigint,
    status int NOT NULL DEFAULT 1,
    start_time timestamp,
    end_time timestamp,
    finish_time timestamp,
    target varchar(255),
    description text,
    sort int NOT NULL DEFAULT 0,
    creator varchar(64) DEFAULT '',
    create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    tenant_id bigint NOT NULL DEFAULT 0
);

CREATE SEQUENCE IF NOT EXISTS pms_work_item_status_seq;
CREATE TABLE IF NOT EXISTS pms_work_item_status (
    id bigint NOT NULL DEFAULT nextval('pms_work_item_status_seq') PRIMARY KEY,
    project_id bigint NOT NULL,
    work_item_type int NOT NULL,
    name varchar(50) NOT NULL,
    status_type int NOT NULL,
    description varchar(255),
    board_name varchar(50),
    system_code varchar(20),
    default_status boolean NOT NULL DEFAULT FALSE,
    sort int NOT NULL DEFAULT 0,
    creator varchar(64) DEFAULT '',
    create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    tenant_id bigint NOT NULL DEFAULT 0
);

CREATE SEQUENCE IF NOT EXISTS pms_work_item_board_seq;
CREATE TABLE IF NOT EXISTS pms_work_item_board (
    id bigint NOT NULL DEFAULT nextval('pms_work_item_board_seq') PRIMARY KEY,
    project_id bigint NOT NULL,
    work_item_type int NOT NULL,
    name varchar(50) NOT NULL,
    sort int NOT NULL DEFAULT 0,
    creator varchar(64) DEFAULT '',
    create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    tenant_id bigint NOT NULL DEFAULT 0
);

CREATE SEQUENCE IF NOT EXISTS pms_work_item_seq;
CREATE TABLE IF NOT EXISTS pms_work_item (
    id bigint NOT NULL DEFAULT nextval('pms_work_item_seq') PRIMARY KEY,
    project_id bigint NOT NULL,
    type int NOT NULL,
    serial_number int NOT NULL,
    name varchar(100) NOT NULL,
    description text,
    priority int NOT NULL,
    assignee_user_id bigint,
    status_id bigint NOT NULL,
    status int NOT NULL,
    lifecycle_status int NOT NULL DEFAULT 1,
    archive_time timestamp,
    recycle_time timestamp,
    iteration_id bigint,
    parent_id bigint,
    related_requirement_id bigint,
    defect_type int,
    start_time timestamp,
    end_time timestamp,
    estimated_hours int,
    progress int NOT NULL DEFAULT 0,
    file_urls varchar(5000),
    label_ids varchar(5000),
    sort int NOT NULL DEFAULT 0,
    creator varchar(64) DEFAULT '',
    create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    tenant_id bigint NOT NULL DEFAULT 0
);

CREATE SEQUENCE IF NOT EXISTS pms_work_item_member_seq;
CREATE TABLE IF NOT EXISTS pms_work_item_member (
    id bigint NOT NULL DEFAULT nextval('pms_work_item_member_seq') PRIMARY KEY,
    project_id bigint NOT NULL,
    work_item_id bigint NOT NULL,
    user_id bigint NOT NULL,
    creator varchar(64) DEFAULT '',
    create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    tenant_id bigint NOT NULL DEFAULT 0
);

CREATE SEQUENCE IF NOT EXISTS pms_work_item_user_sort_seq;
CREATE TABLE IF NOT EXISTS pms_work_item_user_sort (
    id bigint NOT NULL DEFAULT nextval('pms_work_item_user_sort_seq') PRIMARY KEY,
    project_id bigint NOT NULL,
    work_item_id bigint NOT NULL,
    user_id bigint NOT NULL,
    sort int NOT NULL DEFAULT 0,
    creator varchar(64) DEFAULT '',
    create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    tenant_id bigint NOT NULL DEFAULT 0,
    CONSTRAINT uk_tenant_project_work_item_user_deleted
        UNIQUE (tenant_id, project_id, work_item_id, user_id, deleted)
);

CREATE SEQUENCE IF NOT EXISTS pms_work_item_work_log_seq;
CREATE TABLE IF NOT EXISTS pms_work_item_work_log (
    id bigint NOT NULL DEFAULT nextval('pms_work_item_work_log_seq') PRIMARY KEY,
    project_id bigint NOT NULL,
    work_item_id bigint NOT NULL,
    actual_hours int NOT NULL,
    remaining_hours int NOT NULL DEFAULT 0,
    description varchar(500),
    creator varchar(64) DEFAULT '',
    create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    tenant_id bigint NOT NULL DEFAULT 0
);

CREATE SEQUENCE IF NOT EXISTS pms_work_item_label_seq;
CREATE TABLE IF NOT EXISTS pms_work_item_label (
    id bigint NOT NULL DEFAULT nextval('pms_work_item_label_seq') PRIMARY KEY,
    name varchar(50) NOT NULL,
    color varchar(20) NOT NULL,
    creator varchar(64) DEFAULT '',
    create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    tenant_id bigint NOT NULL DEFAULT 0
);

CREATE SEQUENCE IF NOT EXISTS pms_work_item_comment_seq;
CREATE TABLE IF NOT EXISTS pms_work_item_comment (
    id bigint NOT NULL DEFAULT nextval('pms_work_item_comment_seq') PRIMARY KEY,
    work_item_id bigint NOT NULL,
    user_id bigint NOT NULL,
    main_id bigint NOT NULL DEFAULT 0,
    reply_user_id bigint,
    content varchar(2000) NOT NULL,
    creator varchar(64) DEFAULT '',
    create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    tenant_id bigint NOT NULL DEFAULT 0
);

CREATE SEQUENCE IF NOT EXISTS pms_work_item_activity_seq;
CREATE TABLE IF NOT EXISTS pms_work_item_activity (
    id bigint NOT NULL DEFAULT nextval('pms_work_item_activity_seq') PRIMARY KEY,
    project_id bigint NOT NULL,
    work_item_id bigint NOT NULL,
    operator_user_id bigint NOT NULL,
    content varchar(500) NOT NULL,
    creator varchar(64) DEFAULT '',
    create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    tenant_id bigint NOT NULL DEFAULT 0
);

ALTER TABLE pms_project
    ADD COLUMN IF NOT EXISTS code varchar(16),
    ADD COLUMN IF NOT EXISTS health_status smallint NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS lead_user_id bigint,
    ADD COLUMN IF NOT EXISTS dept_id bigint,
    ADD COLUMN IF NOT EXISTS color varchar(32);
CREATE UNIQUE INDEX IF NOT EXISTS uk_pms_project_tenant_code
    ON pms_project (tenant_id, code) WHERE deleted = 0;

ALTER TABLE pms_work_item
    ADD COLUMN IF NOT EXISTS accepted_at timestamp,
    ADD COLUMN IF NOT EXISTS completed_at timestamp,
    ADD COLUMN IF NOT EXISTS actual_start_time timestamp,
    ADD COLUMN IF NOT EXISTS return_count int NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS return_reason varchar(500),
    ADD COLUMN IF NOT EXISTS is_milestone boolean NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS requires_approval boolean NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS archived_owner_id bigint;
CREATE INDEX IF NOT EXISTS idx_pms_work_item_proj_parent_status
    ON pms_work_item (project_id, parent_id, status_id);
CREATE INDEX IF NOT EXISTS idx_pms_work_item_assignee_parent
    ON pms_work_item (assignee_user_id, parent_id);

-- Project activities have no task.
ALTER TABLE pms_work_item_activity ALTER COLUMN work_item_id DROP NOT NULL;
ALTER TABLE pms_work_item_activity
    ADD COLUMN IF NOT EXISTS action_code varchar(64),
    ADD COLUMN IF NOT EXISTS action_params varchar(2000);

ALTER TABLE pms_work_item_label
    ADD COLUMN IF NOT EXISTS project_id bigint NOT NULL DEFAULT 0;

CREATE SEQUENCE IF NOT EXISTS pms_task_draft_seq;
CREATE TABLE IF NOT EXISTS pms_task_draft (
    id bigint NOT NULL DEFAULT nextval('pms_task_draft_seq') PRIMARY KEY,
    project_id bigint NOT NULL,
    user_id bigint NOT NULL,
    payload text NOT NULL,
    creator varchar(64) DEFAULT '',
    create_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updater varchar(64) DEFAULT '',
    update_time timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    tenant_id bigint NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_pms_task_draft_user_project
    ON pms_task_draft (user_id, project_id);

-- Keep existing dictionary rows; only add the workspace priority when its type exists.
INSERT INTO system_dict_data (id, sort, label, value, dict_type, status, color_type, remark)
SELECT nextval('system_dict_data_seq'), 5, '紧急', '4', 'pms_work_item_priority', 0, 'danger', 'URGENT'
WHERE EXISTS (
    SELECT 1 FROM system_dict_type WHERE type = 'pms_work_item_priority' AND deleted = 0
) AND NOT EXISTS (
    SELECT 1 FROM system_dict_data
    WHERE dict_type = 'pms_work_item_priority' AND value = '4' AND deleted = 0
)
ON CONFLICT DO NOTHING;

-- The running workspace uses tenant 1; project 0 denotes its shared labels.
INSERT INTO pms_work_item_label (name, color, project_id, tenant_id)
SELECT seed.name, seed.color, 0, 1
FROM (VALUES
    ('i18n', '#3b82f6'),
    ('验收', '#7652c2'),
    ('运维', '#2e8456'),
    ('UI', '#ec4899'),
    ('文档', '#64748b'),
    ('权限', '#c88a14')
) AS seed(name, color)
WHERE NOT EXISTS (
    SELECT 1 FROM pms_work_item_label existing
    WHERE existing.name = seed.name AND existing.project_id = 0
        AND existing.tenant_id = 1 AND existing.deleted = 0
)
ON CONFLICT DO NOTHING;

COMMIT;
