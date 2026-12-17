-- REQ-002，业务时间统一按UTC+08:00本地秒保存。
CREATE TABLE inbound_record (
    inbound_id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY COMMENT '内部入库ID',
    inbound_no CHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL UNIQUE COMMENT '入库业务编号',
    company_id BIGINT UNSIGNED NOT NULL COMMENT '固定公司ID',
    tracking_no VARCHAR(30) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '规范化运单号',
    receiver_name VARCHAR(50) NOT NULL COMMENT '收件人姓名',
    receiver_phone CHAR(11) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '收件手机号',
    location_code CHAR(3) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '固定层位',
    pickup_code CHAR(6) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '取件码',
    package_status VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'PENDING_PICKUP' COMMENT '包裹状态',
    arrived_at DATETIME NOT NULL COMMENT '到站时间',
    inbound_operator_id BIGINT UNSIGNED NOT NULL COMMENT '入库工作人员',
    previous_inbound_id BIGINT UNSIGNED NULL UNIQUE COMMENT '同一包裹上次入库ID',
    version BIGINT NOT NULL DEFAULT 0 COMMENT '办理版本',
    open_guard TINYINT GENERATED ALWAYS AS
        (IF(package_status IN ('PICKED_UP','RETURNED'),NULL,1)) STORED COMMENT '未办结唯一标识',
    UNIQUE KEY uq_inbound_open(company_id,tracking_no,open_guard),
    UNIQUE KEY uq_inbound_code(pickup_code,open_guard),
    KEY idx_inbound_arrived(arrived_at,inbound_id),
    KEY idx_inbound_status(package_status,arrived_at,inbound_id),
    FOREIGN KEY (company_id) REFERENCES courier_company(company_id) ON DELETE RESTRICT,
    FOREIGN KEY (location_code) REFERENCES storage_location(location_code),
    FOREIGN KEY (inbound_operator_id) REFERENCES account(account_id),
    FOREIGN KEY (previous_inbound_id) REFERENCES inbound_record(inbound_id),
    CHECK (package_status IN ('PENDING_PICKUP','REFUSED_PENDING_RETURN','RETURNING','PICKED_UP','RETURNED')),
    CHECK (REGEXP_LIKE(inbound_no,'^RK[0-9]{14}$','c')),
    CHECK (REGEXP_LIKE(tracking_no,'^[A-Z0-9-]{1,30}$','c')),
    CHECK (REGEXP_LIKE(receiver_name,'[^[:space:]]')),
    CHECK (REGEXP_LIKE(receiver_phone,'^1[0-9]{10}$','c')),
    CHECK (REGEXP_LIKE(pickup_code,'^[A-Z0-9]{6}$','c'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='收件入库';

CREATE TABLE package_account_link (
    inbound_id BIGINT UNSIGNED PRIMARY KEY COMMENT '入库ID',
    account_id BIGINT UNSIGNED NULL COMMENT '当前归属学生',
    link_status VARCHAR(3) GENERATED ALWAYS AS (IF(account_id IS NULL,'待关联','已关联')) STORED COMMENT '关联状态',
    link_method VARCHAR(8) NULL COMMENT '关联方式',
    linked_at DATETIME NULL COMMENT '关联时间',
    linked_by BIGINT UNSIGNED NULL COMMENT '人工办理人',
    KEY idx_link_account(account_id,inbound_id),
    FOREIGN KEY (inbound_id) REFERENCES inbound_record(inbound_id),
    FOREIGN KEY (account_id) REFERENCES account(account_id),
    FOREIGN KEY (linked_by) REFERENCES account(account_id),
    CHECK ((account_id IS NULL AND link_method IS NULL AND linked_at IS NULL AND linked_by IS NULL)
        OR (account_id IS NOT NULL AND linked_at IS NOT NULL AND link_method IS NOT NULL AND
        ((link_method='自动匹配' AND linked_by IS NULL) OR
         (link_method IN ('人工补关联','手机号更正') AND linked_by IS NOT NULL))))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='包裹当前归属';

CREATE TABLE inbound_duplicate_confirmation (
    confirmation_id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY COMMENT '核对ID',
    inbound_id BIGINT UNSIGNED NOT NULL COMMENT '命中入库ID',
    is_duplicate TINYINT NOT NULL COMMENT '同一包裹为1，不同为0',
    confirmed_by BIGINT UNSIGNED NOT NULL COMMENT '核对人',
    confirmed_at DATETIME NOT NULL COMMENT '核对时间',
    FOREIGN KEY (inbound_id) REFERENCES inbound_record(inbound_id),
    FOREIGN KEY (confirmed_by) REFERENCES account(account_id),
    CHECK (is_duplicate IN (0,1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='查重确认';

CREATE TABLE return_record (
    return_id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY COMMENT '内部退件ID',
    return_no CHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL UNIQUE COMMENT '退件业务编号',
    inbound_id BIGINT UNSIGNED NOT NULL UNIQUE COMMENT '入库ID',
    refusal_request_no VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NULL UNIQUE COMMENT '有效拒收申请号',
    return_source VARCHAR(4) NOT NULL COMMENT '发起来源',
    return_reason VARCHAR(20) NOT NULL COMMENT '核实原因',
    reason_detail VARCHAR(200) NULL COMMENT '补充说明',
    return_destination VARCHAR(20) NOT NULL COMMENT '退回去向',
    started_at DATETIME NOT NULL COMMENT '开始时间',
    started_by BIGINT UNSIGNED NOT NULL COMMENT '开始办理人',
    completed_at DATETIME NULL COMMENT '首次交接完成时间',
    handler_id BIGINT UNSIGNED NULL COMMENT '完成办理人',
    is_completed TINYINT GENERATED ALWAYS AS (completed_at IS NOT NULL) STORED COMMENT '完成标记',
    KEY idx_return_completed(completed_at),
    KEY idx_return_started(started_at),
    FOREIGN KEY (inbound_id) REFERENCES inbound_record(inbound_id),
    FOREIGN KEY (started_by) REFERENCES account(account_id),
    FOREIGN KEY (handler_id) REFERENCES account(account_id),
    CHECK (REGEXP_LIKE(return_no,'^TJ[0-9]{14}$','c')),
    CHECK ((return_source='学生拒收' AND refusal_request_no IS NOT NULL AND TRIM(refusal_request_no)<>'')
        OR (return_source='人工异常' AND refusal_request_no IS NULL AND return_reason<>'学生拒收')),
    CHECK (return_reason IN ('学生拒收','包装破损','面单信息不全或污损','错分错投','违禁品或无法投递','其他')),
    CHECK (return_reason<>'其他' OR (reason_detail IS NOT NULL AND REGEXP_LIKE(reason_detail,'[^[:space:]]'))),
    CHECK (return_destination IN ('退回原快递公司','退回寄件人')),
    CHECK ((completed_at IS NULL)=(handler_id IS NULL) AND (completed_at IS NULL OR completed_at>=started_at))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='退件办理';

CREATE TABLE record_correction (
    correction_id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY COMMENT '更正ID',
    target_inbound_id BIGINT UNSIGNED NULL COMMENT '目标入库ID',
    target_return_id BIGINT UNSIGNED NULL COMMENT '目标退件ID',
    target_type VARCHAR(8) GENERATED ALWAYS AS (IF(target_return_id IS NULL,'入库记录','退件记录')) STORED COMMENT '对象类型',
    record_completed TINYINT GENERATED ALWAYS AS (note IS NOT NULL) VIRTUAL COMMENT '办理时已完成',
    correction_method VARCHAR(10) GENERATED ALWAYS AS (IF(note IS NULL,'字段更正','追加说明')) VIRTUAL COMMENT '更正方式',
    field_name VARCHAR(32) NULL COMMENT '实际变化字段',
    before_content VARCHAR(200) NULL COMMENT '字段原值',
    after_content VARCHAR(200) NULL COMMENT '字段新值',
    previous_account_id BIGINT UNSIGNED NULL COMMENT '归属变化前学生',
    new_account_id BIGINT UNSIGNED NULL COMMENT '归属变化后学生',
    ended_request_no VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NULL UNIQUE COMMENT '因更正终止的申请',
    reason VARCHAR(200) NOT NULL COMMENT '更正原因',
    note VARCHAR(500) NULL COMMENT '完成后追加说明',
    operator_id BIGINT UNSIGNED NOT NULL COMMENT '办理人',
    corrected_at DATETIME NOT NULL COMMENT '更正时间',
    FOREIGN KEY (target_inbound_id) REFERENCES inbound_record(inbound_id),
    FOREIGN KEY (target_return_id) REFERENCES return_record(return_id),
    FOREIGN KEY (operator_id) REFERENCES account(account_id),
    FOREIGN KEY (previous_account_id) REFERENCES account(account_id),
    FOREIGN KEY (new_account_id) REFERENCES account(account_id),
    CHECK ((target_inbound_id IS NULL)<>(target_return_id IS NULL)),
    CHECK (REGEXP_LIKE(reason,'[^[:space:]]')),
    CHECK ((note IS NOT NULL AND REGEXP_LIKE(note,'[^[:space:]]') AND field_name IS NULL
        AND before_content IS NULL AND after_content IS NULL)
        OR (note IS NULL AND field_name IS NOT NULL AND
        ((target_inbound_id IS NOT NULL AND field_name IN ('trackingNo','receiverName','receiverPhone','locationCode'))
        OR (target_return_id IS NOT NULL AND field_name IN ('returnReason','reasonDetail','returnDestination')))
        AND NOT (CAST(before_content AS BINARY) <=> CAST(after_content AS BINARY))))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='逐次更正及追加说明';

CREATE TABLE inbound_daily_sequence (
    kind CHAR(2) NOT NULL COMMENT 'RK或TJ',
    business_day DATE NOT NULL COMMENT '东八区业务日',
    last_no INT NOT NULL COMMENT '已分配流水',
    PRIMARY KEY(kind,business_day),
    CHECK (kind IN ('RK','TJ') AND last_no BETWEEN 0 AND 999999)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='入库退件日流水';

CREATE TABLE inbound_submission (
    operator_id BIGINT UNSIGNED NOT NULL COMMENT '办理人',
    operation VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '业务动作',
    submission_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '客户端提交标识',
    fingerprint BINARY(32) NOT NULL COMMENT '请求摘要',
    receipt JSON NULL COMMENT '原办理结果，事务内暂为空',
    PRIMARY KEY(operator_id,operation,submission_id),
    FOREIGN KEY (operator_id) REFERENCES account(account_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='重复提交回读';
