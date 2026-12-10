-- REQ-001三张公共表与DATA-001-11、12初始清单。

CREATE TABLE account (
    account_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '内部账号ID',
    account_no VARCHAR(8) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '登录账号',
    account_name VARCHAR(50) NOT NULL COMMENT '账号姓名',
    bound_phone CHAR(11) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '绑定手机号',
    password_hash VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '密码哈希',
    role_code VARCHAR(7) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '固定角色编码',
    must_change_password TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '强制改密标记',
    PRIMARY KEY (account_id),
    CONSTRAINT uq_account_no UNIQUE (account_no),
    CONSTRAINT uq_account_bound_phone UNIQUE (bound_phone),
    CONSTRAINT ck_account_role CHECK (role_code IN ('student', 'staff', 'admin')),
    CONSTRAINT ck_account_no_role CHECK (
        CHAR_LENGTH(account_no) = 8 AND
        CASE CAST(role_code AS BINARY)
            WHEN 'student' THEN REGEXP_LIKE(account_no, '^[0-9]{8}$', 'c')
            WHEN 'staff' THEN REGEXP_LIKE(account_no, '^staff[0-9]{3}$', 'c')
            WHEN 'admin' THEN REGEXP_LIKE(account_no, '^admin[0-9]{3}$', 'c')
            ELSE FALSE
        END
    ),
    CONSTRAINT ck_account_bound_phone CHECK (
        CHAR_LENGTH(bound_phone) = 11 AND REGEXP_LIKE(bound_phone, '^1[0-9]{10}$', 'c')
    ),
    CONSTRAINT ck_account_name_nonblank CHECK (REGEXP_LIKE(account_name, '[^[:space:]]', 'c')),
    CONSTRAINT ck_account_change CHECK (must_change_password IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='账号';

CREATE TABLE courier_company (
    company_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '内部公司ID',
    company_name VARCHAR(50) NOT NULL COMMENT '当前公司名称',
    PRIMARY KEY (company_id),
    CONSTRAINT uq_courier_company_name UNIQUE (company_name),
    CONSTRAINT ck_courier_company_name CHECK (REGEXP_LIKE(company_name, '[^[:space:]]', 'c'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='快递公司';

CREATE TABLE storage_location (
    location_code CHAR(3) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '固定层位',
    PRIMARY KEY (location_code),
    CONSTRAINT ck_location_code CHECK (
        CHAR_LENGTH(location_code) = 3 AND LEFT(location_code, 1) BETWEEN 'A' AND 'L'
        AND SUBSTRING(location_code, 2, 1) = '-' AND RIGHT(location_code, 1) BETWEEN '1' AND '6'
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='固定存放位置';

INSERT INTO courier_company (company_name) VALUES
    ('顺丰速运'),
    ('京东快递'),
    ('韵达快递'),
    ('中通快递'),
    ('圆通速递'),
    ('申通快递'),
    ('极兔速递'),
    ('德邦快递'),
    ('中国邮政'),
    ('邮政EMS'),
    ('菜鸟速递'),
    ('跨越速运');

INSERT INTO storage_location (location_code) VALUES
    ('A-1'), ('A-2'), ('A-3'), ('A-4'), ('A-5'), ('A-6'),
    ('B-1'), ('B-2'), ('B-3'), ('B-4'), ('B-5'), ('B-6'),
    ('C-1'), ('C-2'), ('C-3'), ('C-4'), ('C-5'), ('C-6'),
    ('D-1'), ('D-2'), ('D-3'), ('D-4'), ('D-5'), ('D-6'),
    ('E-1'), ('E-2'), ('E-3'), ('E-4'), ('E-5'), ('E-6'),
    ('F-1'), ('F-2'), ('F-3'), ('F-4'), ('F-5'), ('F-6'),
    ('G-1'), ('G-2'), ('G-3'), ('G-4'), ('G-5'), ('G-6'),
    ('H-1'), ('H-2'), ('H-3'), ('H-4'), ('H-5'), ('H-6'),
    ('I-1'), ('I-2'), ('I-3'), ('I-4'), ('I-5'), ('I-6'),
    ('J-1'), ('J-2'), ('J-3'), ('J-4'), ('J-5'), ('J-6'),
    ('K-1'), ('K-2'), ('K-3'), ('K-4'), ('K-5'), ('K-6'),
    ('L-1'), ('L-2'), ('L-3'), ('L-4'), ('L-5'), ('L-6');
