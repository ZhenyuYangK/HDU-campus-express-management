-- REQ-004寄件与取消模块表结构，业务时间统一按UTC+08:00本地秒保存。

CREATE TABLE shipment_no_seq (
    biz_date CHAR(8) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'UTC+08:00业务日期yyyyMMdd',
    current_seq INT UNSIGNED NOT NULL COMMENT '当日已分配最大流水号',
    PRIMARY KEY (biz_date),
    CONSTRAINT ck_shipment_no_seq_date CHECK (CHAR_LENGTH(biz_date) = 8 AND REGEXP_LIKE(biz_date, '^[0-9]{8}$', 'c')),
    CONSTRAINT ck_shipment_no_seq_range CHECK (current_seq BETWEEN 1 AND 999999)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='寄件申请当日流水序号';

CREATE TABLE shipment_application (
    application_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '内部寄件申请ID',
    application_no CHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '寄件申请编号',
    submit_token VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '提交幂等标识',
    applicant_account_id BIGINT UNSIGNED NOT NULL COMMENT '提交学生账号ID',
    shipment_status VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'PENDING_ACCEPTANCE' COMMENT '寄件状态',
    sender_name VARCHAR(50) NOT NULL COMMENT '寄件人姓名',
    sender_phone CHAR(11) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '寄件人手机号',
    recipient_name VARCHAR(50) NOT NULL COMMENT '收件人姓名',
    recipient_phone CHAR(11) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '收件人手机号',
    recipient_address VARCHAR(200) NOT NULL COMMENT '收件详细地址',
    item_description VARCHAR(200) NOT NULL COMMENT '物品说明',
    submitted_at DATETIME(0) NOT NULL COMMENT '申请提交时间（UTC+08:00）',
    accepted_by_account_id BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '受理工作人员账号ID',
    accepted_at DATETIME(0) NULL DEFAULT NULL COMMENT '受理时间（UTC+08:00）',
    company_id BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '寄出快递公司ID',
    tracking_no VARCHAR(30) CHARACTER SET ascii COLLATE ascii_bin NULL DEFAULT NULL COMMENT '规范化运单号',
    dispatched_by_account_id BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '寄出办理工作人员账号ID',
    dispatched_at DATETIME(0) NULL DEFAULT NULL COMMENT '寄出完成时间（UTC+08:00）',
    cancel_method VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NULL DEFAULT NULL COMMENT '取消方式',
    cancelled_by_account_id BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '取消操作人账号ID',
    cancelled_at DATETIME(0) NULL DEFAULT NULL COMMENT '取消时间（UTC+08:00）',
    cancel_reason VARCHAR(200) NULL DEFAULT NULL COMMENT '取消原因',
    PRIMARY KEY (application_id),
    CONSTRAINT uq_shipment_application_no UNIQUE (application_no),
    CONSTRAINT uq_shipment_applicant_token UNIQUE (applicant_account_id, submit_token),
    CONSTRAINT uq_shipment_company_tracking UNIQUE (company_id, tracking_no),
    KEY idx_shipment_applicant_submitted (applicant_account_id, submitted_at DESC, application_no ASC),
    KEY idx_shipment_status_submitted (shipment_status, submitted_at DESC, application_no ASC),
    KEY idx_shipment_submitted_no (submitted_at DESC, application_no ASC),
    KEY idx_shipment_tracking_no (tracking_no),
    KEY idx_shipment_dispatched_at (dispatched_at),
    KEY idx_shipment_cancelled_at (cancelled_at),
    CONSTRAINT fk_shipment_applicant FOREIGN KEY (applicant_account_id) REFERENCES account (account_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_shipment_accepted_by FOREIGN KEY (accepted_by_account_id) REFERENCES account (account_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_shipment_company FOREIGN KEY (company_id) REFERENCES courier_company (company_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_shipment_dispatched_by FOREIGN KEY (dispatched_by_account_id) REFERENCES account (account_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_shipment_cancelled_by FOREIGN KEY (cancelled_by_account_id) REFERENCES account (account_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT ck_shipment_application_no CHECK (CHAR_LENGTH(application_no) = 16 AND REGEXP_LIKE(application_no, '^JJ[0-9]{14}$', 'c')),
    CONSTRAINT ck_shipment_submit_token CHECK (REGEXP_LIKE(submit_token, '^[A-Za-z0-9_-]{1,64}$', 'c')),
    CONSTRAINT ck_shipment_status CHECK (shipment_status IN ('PENDING_ACCEPTANCE', 'ACCEPTED', 'DISPATCHED', 'CANCELLED')),
    CONSTRAINT ck_shipment_sender_name CHECK (REGEXP_LIKE(sender_name, '[^[:space:]]', 'c')),
    CONSTRAINT ck_shipment_sender_phone CHECK (CHAR_LENGTH(sender_phone) = 11 AND REGEXP_LIKE(sender_phone, '^1[0-9]{10}$', 'c')),
    CONSTRAINT ck_shipment_recipient_name CHECK (REGEXP_LIKE(recipient_name, '[^[:space:]]', 'c')),
    CONSTRAINT ck_shipment_recipient_phone CHECK (CHAR_LENGTH(recipient_phone) = 11 AND REGEXP_LIKE(recipient_phone, '^1[0-9]{10}$', 'c')),
    CONSTRAINT ck_shipment_recipient_address CHECK (REGEXP_LIKE(recipient_address, '[^[:space:]]', 'c')),
    CONSTRAINT ck_shipment_item_desc CHECK (REGEXP_LIKE(item_description, '[^[:space:]]', 'c')),
    CONSTRAINT ck_shipment_tracking_no CHECK (tracking_no IS NULL OR REGEXP_LIKE(tracking_no, '^[A-Z0-9-]{1,30}$', 'c')),
    CONSTRAINT ck_shipment_cancel_method CHECK (cancel_method IS NULL OR cancel_method IN ('STUDENT_CANCEL', 'STAFF_CANCEL')),
    CONSTRAINT ck_shipment_lifecycle CHECK (
        (shipment_status = 'PENDING_ACCEPTANCE'
            AND accepted_by_account_id IS NULL AND accepted_at IS NULL
            AND company_id IS NULL AND tracking_no IS NULL AND dispatched_by_account_id IS NULL AND dispatched_at IS NULL
            AND cancel_method IS NULL AND cancelled_by_account_id IS NULL AND cancelled_at IS NULL AND cancel_reason IS NULL)
        OR (shipment_status = 'ACCEPTED'
            AND accepted_by_account_id IS NOT NULL AND accepted_at IS NOT NULL AND accepted_at >= submitted_at
            AND company_id IS NULL AND tracking_no IS NULL AND dispatched_by_account_id IS NULL AND dispatched_at IS NULL
            AND cancel_method IS NULL AND cancelled_by_account_id IS NULL AND cancelled_at IS NULL AND cancel_reason IS NULL)
        OR (shipment_status = 'DISPATCHED'
            AND accepted_by_account_id IS NOT NULL AND accepted_at IS NOT NULL AND accepted_at >= submitted_at
            AND company_id IS NOT NULL AND tracking_no IS NOT NULL AND dispatched_by_account_id IS NOT NULL AND dispatched_at IS NOT NULL AND dispatched_at >= accepted_at
            AND cancel_method IS NULL AND cancelled_by_account_id IS NULL AND cancelled_at IS NULL AND cancel_reason IS NULL)
        OR (shipment_status = 'CANCELLED'
            AND company_id IS NULL AND tracking_no IS NULL AND dispatched_by_account_id IS NULL AND dispatched_at IS NULL
            AND cancel_method IS NOT NULL AND cancelled_by_account_id IS NOT NULL AND cancelled_at IS NOT NULL AND cancelled_at >= submitted_at
            AND ((cancel_method = 'STUDENT_CANCEL' AND accepted_by_account_id IS NULL AND accepted_at IS NULL AND cancelled_by_account_id = applicant_account_id AND cancel_reason IS NULL)
                OR (cancel_method = 'STAFF_CANCEL' AND accepted_by_account_id IS NOT NULL AND accepted_at IS NOT NULL AND accepted_at >= submitted_at AND cancelled_at >= accepted_at AND cancel_reason IS NOT NULL AND REGEXP_LIKE(cancel_reason, '[^[:space:]]', 'c'))))
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='寄件申请';

CREATE TABLE shipment_correction (
    correction_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '内部更正记录ID',
    application_id BIGINT UNSIGNED NOT NULL COMMENT '所属寄件申请ID',
    correction_type VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '更正类型',
    status_at_correction VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '更正时寄件状态',
    correction_reason VARCHAR(200) NOT NULL COMMENT '更正原因',
    correction_note VARCHAR(500) NULL DEFAULT NULL COMMENT '更正说明',
    corrected_by_account_id BIGINT UNSIGNED NOT NULL COMMENT '更正工作人员账号ID',
    corrected_at DATETIME(0) NOT NULL COMMENT '更正时间（UTC+08:00）',
    PRIMARY KEY (correction_id),
    KEY idx_correction_app_time (application_id, corrected_at DESC, correction_id DESC),
    CONSTRAINT fk_correction_application FOREIGN KEY (application_id) REFERENCES shipment_application (application_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_correction_operator FOREIGN KEY (corrected_by_account_id) REFERENCES account (account_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT ck_correction_type CHECK (correction_type IN ('FIELD_EDIT', 'APPEND_NOTE')),
    CONSTRAINT ck_correction_status_match CHECK (
        (correction_type = 'FIELD_EDIT' AND status_at_correction IN ('PENDING_ACCEPTANCE', 'ACCEPTED'))
        OR (correction_type = 'APPEND_NOTE' AND status_at_correction IN ('DISPATCHED', 'CANCELLED'))
    ),
    CONSTRAINT ck_correction_reason CHECK (REGEXP_LIKE(correction_reason, '[^[:space:]]', 'c')),
    CONSTRAINT ck_correction_note CHECK (
        (correction_type = 'APPEND_NOTE' AND correction_note IS NOT NULL AND REGEXP_LIKE(correction_note, '[^[:space:]]', 'c'))
        OR (correction_type = 'FIELD_EDIT' AND (correction_note IS NULL OR REGEXP_LIKE(correction_note, '[^[:space:]]', 'c')))
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='寄件更正记录';

CREATE TABLE shipment_correction_item (
    item_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '内部明细ID',
    correction_id BIGINT UNSIGNED NOT NULL COMMENT '所属更正记录ID',
    field_code VARCHAR(24) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '变更字段代码',
    old_value VARCHAR(200) NOT NULL COMMENT '变更前原值',
    new_value VARCHAR(200) NOT NULL COMMENT '变更后新值',
    PRIMARY KEY (item_id),
    CONSTRAINT uq_correction_item_field UNIQUE (correction_id, field_code),
    CONSTRAINT fk_correction_item_header FOREIGN KEY (correction_id) REFERENCES shipment_correction (correction_id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT ck_correction_item_field CHECK (field_code IN ('sender_name', 'sender_phone', 'recipient_name', 'recipient_phone', 'recipient_address', 'item_description')),
    CONSTRAINT ck_correction_item_old CHECK (REGEXP_LIKE(old_value, '[^[:space:]]', 'c')),
    CONSTRAINT ck_correction_item_new CHECK (REGEXP_LIKE(new_value, '[^[:space:]]', 'c')),
    CONSTRAINT ck_correction_item_diff CHECK (CAST(old_value AS BINARY) <> CAST(new_value AS BINARY))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='寄件更正字段明细';
