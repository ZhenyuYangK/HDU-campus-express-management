-- REQ-005业务统计参考数据，统计结果与查询条件按ADR-011第9项不落库。
CREATE TABLE statistic_view_role (
    role_code VARCHAR(7) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '统计查看角色代码',
    PRIMARY KEY (role_code),
    CONSTRAINT ck_statistic_view_role CHECK (role_code IN ('admin', 'staff'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='统计查看角色';

INSERT INTO statistic_view_role (role_code) VALUES ('admin'), ('staff');

CREATE TABLE statistic_indicator (
    indicator_code VARCHAR(24) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '指标稳定代码',
    indicator_name VARCHAR(20) NOT NULL COMMENT '指标名称',
    indicator_type VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '指标类型',
    unit VARCHAR(8) NOT NULL DEFAULT '件' COMMENT '指标单位',
    caliber_text TEXT NOT NULL COMMENT '统计口径说明',
    sort_no TINYINT UNSIGNED NOT NULL COMMENT '展示顺序',
    PRIMARY KEY (indicator_code),
    CONSTRAINT uq_statistic_indicator_name UNIQUE (indicator_name),
    CONSTRAINT uq_statistic_indicator_sort UNIQUE (sort_no),
    CONSTRAINT ck_statistic_indicator_code CHECK (REGEXP_LIKE(indicator_code, '^[A-Z][A-Z0-9_]{1,23}$', 'c')),
    CONSTRAINT ck_statistic_indicator_name CHECK (CHAR_LENGTH(TRIM(indicator_name)) BETWEEN 1 AND 20),
    CONSTRAINT ck_statistic_indicator_type CHECK (indicator_type IN ('PERIOD', 'POINT')),
    CONSTRAINT ck_statistic_indicator_unit CHECK (unit = '件'),
    CONSTRAINT ck_statistic_indicator_caliber CHECK (REGEXP_LIKE(caliber_text, '[^[:space:]]', 'c')),
    CONSTRAINT ck_statistic_indicator_sort CHECK (sort_no BETWEEN 1 AND 7)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='统计指标';

INSERT INTO statistic_indicator (indicator_code, indicator_name, indicator_type, unit, caliber_text, sort_no) VALUES
('PERIOD_INBOUND', '期间入库量', 'PERIOD', '件',
 '按UTC+08:00自然日，统计期间内完成入库的包裹，按到站时间计入；包含已入库待关联包裹，不按当前状态排除已取走；同一包裹只计一次。', 1),
('PERIOD_PICKUP', '期间取件量', 'PERIOD', '件',
 '按UTC+08:00自然日，统计期间内核验通过并确认出库的取件记录，按取件完成时间计入；核验失败不计；同一包裹只计一次。', 2),
('CURRENT_PENDING_PICKUP', '当前待取量', 'POINT', '件',
 '按查询时刻统计正常在库等待领取的包裹；包含待关联包裹，排除已取件、已提交拒收及进入退件流程的包裹；拒收撤回恢复待取后重新计入；不按统计期间筛选。', 3),
('PERIOD_DISPATCH', '期间寄出量', 'PERIOD', '件',
 '按UTC+08:00自然日，统计期间内实际完成寄出的寄件申请，按寄出完成时间计入；不以提交或受理时间替代；同一申请只计一次。', 4),
('PERIOD_EFFECTIVE_REFUSAL', '期间有效拒收量', 'PERIOD', '件',
 '按UTC+08:00自然日，统计期间内提出且当前仍有效的拒收请求所关联的包裹，按拒收请求提交时间计入；已撤回或因归属更正终止的拒收不计，已完成退件仍计入；同一包裹只计一次。', 5),
('PERIOD_RETURN_COMPLETED', '期间退件完成量', 'PERIOD', '件',
 '按UTC+08:00自然日，统计期间内实际完成退回交接的包裹，按退件完成时间计入；包含学生拒收退件与人工异常退件；同一包裹只计一次。', 6),
('PERIOD_SHIPMENT_CANCEL', '期间寄件取消量', 'PERIOD', '件',
 '按UTC+08:00自然日，统计期间内完成取消的寄件申请，按取消完成时间计入；包含学生自主取消与工作人员取消；同一申请只计一次。', 7);
