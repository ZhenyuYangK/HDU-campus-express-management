-- 直接核验无需预选入库记录。成功请求按学生去重，不保存核验输入。
ALTER TABLE pickup_record
    ADD COLUMN submission_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NULL
        COMMENT '直接取件提交标识，按编号办理及历史记录为空',
    ADD UNIQUE KEY uq_pickup_submission(student_id, submission_id);
