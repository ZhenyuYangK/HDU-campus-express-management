-- REQ-003，按东八区本地秒保存。取件凭证输入不落库。
CREATE TABLE pickup_record (
    inbound_id BIGINT UNSIGNED PRIMARY KEY COMMENT '一次入库最多一次取件',
    student_id BIGINT UNSIGNED NOT NULL COMMENT '核验通过的学生',
    picked_up_at DATETIME NOT NULL COMMENT '成功出库时间',
    submitted_version BIGINT NOT NULL COMMENT '办理前包裹版本',
    KEY idx_pickup_time(picked_up_at),
    FOREIGN KEY (inbound_id) REFERENCES inbound_record(inbound_id),
    FOREIGN KEY (student_id) REFERENCES account(account_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学生取件记录';

CREATE TABLE refusal_request (
    request_no CHAR(32) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY COMMENT '拒收申请号',
    inbound_id BIGINT UNSIGNED NOT NULL COMMENT '入库ID',
    student_id BIGINT UNSIGNED NOT NULL COMMENT '原申请学生',
    reason VARCHAR(100) NULL COMMENT '选填原因',
    requested_at DATETIME NOT NULL COMMENT '申请时间',
    submitted_version BIGINT NOT NULL COMMENT '提交前包裹版本',
    handling_status VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '拒收处理状态',
    withdrawn_at DATETIME NULL COMMENT '主动撤回时间',
    withdrawn_version BIGINT NULL COMMENT '撤回前包裹版本',
    correction_id BIGINT UNSIGNED NULL UNIQUE COMMENT '归属更正记录',
    ended_by BIGINT UNSIGNED NULL COMMENT '更正办理人',
    ended_at DATETIME NULL COMMENT '更正终止时间',
    active_guard TINYINT GENERATED ALWAYS AS
        (IF(handling_status IN ('PENDING_RETURN','RETURNING'),1,NULL)) STORED COMMENT '在办标记',
    UNIQUE KEY uq_refusal_active(inbound_id,active_guard),
    UNIQUE KEY uq_refusal_version(inbound_id,submitted_version),
    KEY idx_refusal_time(requested_at),
    FOREIGN KEY (inbound_id) REFERENCES inbound_record(inbound_id),
    FOREIGN KEY (student_id) REFERENCES account(account_id),
    FOREIGN KEY (correction_id) REFERENCES record_correction(correction_id),
    FOREIGN KEY (ended_by) REFERENCES account(account_id),
    CHECK (handling_status IN ('PENDING_RETURN','RETURNING','RETURNED','WITHDRAWN','ENDED_BY_CORRECTION')),
    CHECK ((handling_status='WITHDRAWN')=(withdrawn_at IS NOT NULL)),
    CHECK ((withdrawn_at IS NULL)=(withdrawn_version IS NULL)),
    CHECK ((handling_status='ENDED_BY_CORRECTION')=(correction_id IS NOT NULL)),
    CHECK ((correction_id IS NULL)=(ended_at IS NULL) AND (ended_at IS NULL)=(ended_by IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='拒收申请及终止记录';

CREATE TABLE pickup_attempt (
    student_id BIGINT UNSIGNED PRIMARY KEY COMMENT '按学生账号计数',
    failures TINYINT UNSIGNED NOT NULL COMMENT '连续失败次数',
    paused_until DATETIME NULL COMMENT '自助取件暂停截止时间',
    FOREIGN KEY (student_id) REFERENCES account(account_id),
    CHECK (failures BETWEEN 1 AND 5 AND (failures=5)=(paused_until IS NOT NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='取件核验限次';
