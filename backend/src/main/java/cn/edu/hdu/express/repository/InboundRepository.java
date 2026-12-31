package cn.edu.hdu.express.repository;

import cn.edu.hdu.express.common.exception.ApiException;
import cn.edu.hdu.express.dto.response.InboundResponses.*;
import cn.edu.hdu.express.service.InboundStatistics;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Repository
public class InboundRepository {
    private final JdbcTemplate db;

    public InboundRepository(JdbcTemplate db) {
        this.db = db;
    }

    public record Student(String id, String name, String phone) {}

    public record Parcel(
            String id,
            Row row,
            String account,
            String pickup,
            String returnId,
            String previousNo,
            String operator,
            String studentNo,
            String method,
            OffsetDateTime linked,
            String linkedBy) {}

    private static final String FROM =
            """
            FROM inbound_record i
            JOIN package_account_link l ON i.inbound_id=l.inbound_id
            JOIN courier_company c ON c.company_id=i.company_id
            JOIN account a ON a.account_id=i.inbound_operator_id
            LEFT JOIN account s ON s.account_id=l.account_id
            LEFT JOIN account m ON m.account_id=l.linked_by
            LEFT JOIN inbound_record prev ON prev.inbound_id=i.previous_inbound_id
            LEFT JOIN return_record r ON r.inbound_id=i.inbound_id
            LEFT JOIN account starter ON starter.account_id=r.started_by
            LEFT JOIN account finisher ON finisher.account_id=r.handler_id
            """;
    private static final String SELECT =
            """
            SELECT i.*,c.company_name,l.account_id,l.link_status,l.link_method,l.linked_at,
                   s.account_no student_no,a.account_no operator_no,m.account_no linker,prev.inbound_no previous_no,
                   r.return_id,r.return_no,r.return_source,r.return_reason,r.reason_detail,r.return_destination,
                   r.refusal_request_no,r.started_at,r.completed_at,starter.account_no starter,finisher.account_no finisher
            """
                    + FROM;

    private static OffsetDateTime time(ResultSet rs, String key) throws SQLException {
        var t = rs.getObject(key, LocalDateTime.class);
        return t == null ? null : t.atOffset(ZoneOffset.ofHours(8));
    }

    private Parcel map(ResultSet rs, int index) throws SQLException {
        ReturnInfo ret =
                rs.getString("return_no") == null
                        ? null
                        : new ReturnInfo(
                                rs.getString("return_no"),
                                rs.getString("return_source"),
                                rs.getString("return_reason"),
                                rs.getString("reason_detail"),
                                rs.getString("return_destination"),
                                rs.getString("refusal_request_no"),
                                time(rs, "started_at"),
                                rs.getString("starter"),
                                time(rs, "completed_at"),
                                rs.getString("finisher"));
        var row =
                new Row(
                        rs.getString("inbound_no"),
                        rs.getString("company_id"),
                        rs.getString("company_name"),
                        rs.getString("tracking_no"),
                        rs.getString("receiver_name"),
                        rs.getString("receiver_phone"),
                        rs.getString("location_code"),
                        rs.getString("package_status"),
                        rs.getString("link_status"),
                        time(rs, "arrived_at"),
                        rs.getLong("version"),
                        ret);
        return new Parcel(
                rs.getString("inbound_id"),
                row,
                rs.getString("account_id"),
                rs.getString("pickup_code"),
                rs.getString("return_id"),
                rs.getString("previous_no"),
                rs.getString("operator_no"),
                rs.getString("student_no"),
                rs.getString("link_method"),
                time(rs, "linked_at"),
                rs.getString("linker"));
    }

    public boolean references(String company) {
        return !db.queryForList("SELECT 1 FROM inbound_record WHERE company_id=? LIMIT 1", company)
                .isEmpty();
    }

    public Student student(String value, boolean byPhone, boolean lock) {
        String column = byPhone ? "bound_phone" : "account_no";
        var students =
                db.query(
                        "SELECT account_id,account_name,bound_phone FROM account WHERE"
                                + " role_code='student' AND "
                                + column
                                + "=?"
                                + (lock ? " FOR UPDATE" : ""),
                        (rs, n) -> new Student(rs.getString(1), rs.getString(2), rs.getString(3)),
                        value);
        return students.size() == 1 ? students.getFirst() : null;
    }

    public Parcel find(String no, boolean lock) {
        if (no == null || !no.matches("RK[0-9]{14}")) {
            throw ApiException.invalid("inboundNo", "入库编号格式错误");
        }
        if (lock) {
            var ids =
                    db.queryForList(
                            "SELECT inbound_id FROM inbound_record WHERE inbound_no=? FOR UPDATE",
                            String.class,
                            no);
            if (ids.isEmpty()) throw ApiException.missing("入库记录不存在");
            db.queryForList(
                    "SELECT inbound_id FROM package_account_link WHERE inbound_id=? FOR UPDATE",
                    ids.getFirst());
            db.queryForList(
                    "SELECT return_id FROM return_record WHERE inbound_id=? FOR UPDATE",
                    ids.getFirst());
        }
        return db.query(SELECT + " WHERE i.inbound_no=?", this::map, no).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.missing("入库记录不存在"));
    }

    public String inboundForReturn(String no) {
        if (no == null || !no.matches("TJ[0-9]{14}")) {
            throw ApiException.invalid("returnNo", "退件编号格式错误");
        }
        return db
                .queryForList(
                        """
                        SELECT i.inbound_no FROM return_record r JOIN inbound_record i USING(inbound_id)
                        WHERE r.return_no=?
                        """,
                        String.class,
                        no)
                .stream()
                .findFirst()
                .orElseThrow(() -> ApiException.missing("退件记录不存在"));
    }

    public boolean hasSuccessor(String inboundId) {
        return Boolean.TRUE.equals(
                db.queryForObject(
                        "SELECT EXISTS(SELECT 1 FROM inbound_record WHERE previous_inbound_id=?)",
                        Boolean.class,
                        inboundId));
    }

    public Parcel byTracking(String company, String tracking, boolean open) {
        return db
                .query(
                        SELECT
                                + " WHERE i.company_id=? AND i.tracking_no=? AND i.open_guard IS "
                                + (open ? "NOT NULL" : "NULL")
                                + " ORDER BY i.inbound_id DESC LIMIT 1",
                        this::map,
                        company,
                        tracking)
                .stream()
                .findFirst()
                .orElse(null);
    }

    public record Search(
            String status,
            String link,
            String keyword,
            LocalDateTime start,
            LocalDateTime end,
            boolean pending,
            String source,
            String timeField,
            int page,
            int size) {}

    public record Matches(List<Parcel> records, long count) {}

    public Matches search(Search f) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (f.pending)
            where.append(" AND i.package_status='PENDING_PICKUP' AND l.account_id IS NULL");
        if (f.status != null) {
            where.append(" AND i.package_status=?");
            args.add(f.status);
        }
        if (f.link != null) {
            where.append(" AND l.link_status=?");
            args.add(f.link);
        }
        if (f.source != null) {
            where.append(" AND r.return_source=?");
            args.add(f.source);
        }
        if (f.start != null) {
            String field =
                    switch (f.timeField) {
                        case "startedAt" -> "r.started_at";
                        case "completedAt" -> "r.completed_at";
                        default -> "i.arrived_at";
                    };
            where.append(" AND ").append(field).append(">=? AND ").append(field).append("<?");
            args.add(f.start);
            args.add(f.end);
        }
        if (!f.keyword.isEmpty()) {
            String pattern =
                    "%" + f.keyword.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
            // 中文姓名等非ASCII输入不能直接与ascii_bin列做LIKE比较。
            where.append(" AND (i.receiver_name LIKE ? ESCAPE '!'");
            args.add(pattern);
            if (f.keyword.matches("[A-Za-z0-9-]{1,30}")) {
                where.append(" OR i.tracking_no LIKE ?");
                args.add(pattern.toUpperCase(Locale.ROOT));
            }
            if (f.keyword.matches("(?i)TJ[0-9]{14}")) {
                where.append(" OR r.return_no=?");
                args.add(f.keyword.toUpperCase(Locale.ROOT));
            }
            if (f.keyword.matches("[0-9]{1,11}")) {
                where.append(" OR i.receiver_phone LIKE ?");
                args.add(pattern);
            }
            where.append(")");
        }
        long count =
                db.queryForObject("SELECT COUNT(*) " + FROM + where, Long.class, args.toArray());
        String order = " ORDER BY i.arrived_at DESC,i.inbound_id DESC";
        if (f.pending) {
            order = " ORDER BY i.arrived_at,i.inbound_id";
        } else if ("completedAt".equals(f.timeField)) {
            order = " ORDER BY r.completed_at DESC,i.arrived_at DESC,i.inbound_id DESC";
        }
        args.add(f.size);
        args.add((long) (f.page - 1) * f.size);
        return new Matches(
                db.query(SELECT + where + order + " LIMIT ? OFFSET ?", this::map, args.toArray()),
                count);
    }

    // 当前归属会被手机号更正覆盖。按原始成功回执读取，重放同一提交不会增加历史。
    public List<LinkEvent> linkHistory(String inboundNo) {
        return db.query(
                """
                SELECT s.operation, a.account_no, s.receipt->>'$.linkStatus' AS link_status,
                       s.receipt->>'$.eventTime' AS event_time
                FROM inbound_submission s JOIN account a ON a.account_id=s.operator_id
                WHERE s.operation IN ('register','link') AND s.receipt->>'$.inboundNo'=?
                ORDER BY CAST(s.receipt->>'$.version' AS UNSIGNED)
                """,
                (rs, n) -> new LinkEvent(
                        "register".equals(rs.getString("operation")) ? "自动匹配" : "人工补关联",
                        rs.getString("link_status"),
                        rs.getString("account_no"),
                        OffsetDateTime.parse(rs.getString("event_time"))),
                inboundNo);
    }

    public List<History> history(Parcel p, boolean staff) {
        return db.query(
                """
                SELECT h.*,a.account_no FROM record_correction h JOIN account a ON a.account_id=h.operator_id
                WHERE h.target_inbound_id=? OR h.target_return_id=? ORDER BY h.correction_id DESC
                """,
                (r, n) ->
                        new History(
                                r.getString("target_return_id") == null
                                        ? p.row.inboundNo()
                                        : p.row.returnInfo().returnNo(),
                                r.getString("account_no"),
                                time(r, "corrected_at"),
                                staff ? r.getString("reason") : null,
                                staff ? r.getString("note") : null,
                                r.getString("field_name"),
                                staff ? r.getString("before_content") : null,
                                staff ? r.getString("after_content") : null,
                                staff ? r.getString("previous_account_id") : null,
                                staff ? r.getString("new_account_id") : null),
                p.id,
                p.returnId);
    }

    public record Owned(
            String inboundNo,
            String companyName,
            String trackingNo,
            String locationCode,
            String status,
            OffsetDateTime arrivedAt,
            long version) {}

    public List<Owned> owned(String studentId, int limit, long offset) {
        return db.query(
                """
                SELECT i.inbound_no,c.company_name,i.tracking_no,i.location_code,i.package_status,i.arrived_at,i.version
                FROM package_account_link l JOIN inbound_record i USING(inbound_id)
                JOIN courier_company c ON c.company_id=i.company_id
                WHERE l.account_id=? ORDER BY i.arrived_at DESC,i.inbound_id DESC LIMIT ? OFFSET ?
                """,
                (r, n) ->
                        new Owned(
                                r.getString(1),
                                r.getString(2),
                                r.getString(3),
                                r.getString(4),
                                r.getString(5),
                                time(r, "arrived_at"),
                                r.getLong(7)),
                studentId,
                limit,
                offset);
    }

    public long pendingCount() {
        return db.queryForObject(
                "SELECT COUNT(*) FROM inbound_record WHERE package_status='PENDING_PICKUP'",
                Long.class);
    }

    public long arrivals(LocalDateTime start, LocalDateTime end) {
        return db.queryForObject(
                "SELECT COUNT(*) FROM inbound_record WHERE arrived_at>=? AND arrived_at<?",
                Long.class,
                start,
                end);
    }

    public long completedReturns(LocalDateTime start, LocalDateTime end) {
        return db.queryForObject(
                "SELECT COUNT(*) FROM return_record WHERE completed_at>=? AND completed_at<?",
                Long.class,
                start,
                end);
    }

    public List<InboundStatistics.InboundItem> inboundDetails(
            LocalDateTime start, LocalDateTime end, int limit, long offset) {
        return db.query(
                """
                SELECT i.inbound_no,i.tracking_no,i.arrived_at,i.package_status,i.company_id,
                       c.company_name
                FROM inbound_record i JOIN courier_company c ON c.company_id=i.company_id
                WHERE i.arrived_at>=? AND i.arrived_at<?
                ORDER BY i.arrived_at DESC,i.inbound_no ASC LIMIT ? OFFSET ?
                """,
                (r, n) ->
                        new InboundStatistics.InboundItem(
                                r.getString("inbound_no"),
                                r.getString("tracking_no"),
                                time(r, "arrived_at"),
                                r.getString("package_status"),
                                r.getString("company_id"),
                                r.getString("company_name")),
                start,
                end,
                limit,
                offset);
    }

    public List<InboundStatistics.ReturnItem> returnDetails(
            LocalDateTime start, LocalDateTime end, int limit, long offset) {
        return db.query(
                """
                SELECT r.return_no,i.tracking_no,r.return_source,r.completed_at,i.package_status,
                       i.company_id,c.company_name
                FROM return_record r
                JOIN inbound_record i USING(inbound_id)
                JOIN courier_company c ON c.company_id=i.company_id
                WHERE r.completed_at>=? AND r.completed_at<?
                ORDER BY r.completed_at DESC,r.return_no ASC LIMIT ? OFFSET ?
                """,
                (r, n) ->
                        new InboundStatistics.ReturnItem(
                                r.getString("return_no"),
                                r.getString("tracking_no"),
                                r.getString("return_source"),
                                time(r, "completed_at"),
                                r.getString("package_status"),
                                r.getString("company_id"),
                                r.getString("company_name")),
                start,
                end,
                limit,
                offset);
    }

    public List<InboundStatistics.InboundItem> pendingDetails(int limit, long offset) {
        return db.query(
                """
                SELECT i.inbound_no,i.tracking_no,i.arrived_at,i.package_status,i.company_id,
                       c.company_name
                FROM inbound_record i JOIN courier_company c ON c.company_id=i.company_id
                WHERE i.package_status='PENDING_PICKUP'
                ORDER BY i.arrived_at ASC,i.inbound_no ASC LIMIT ? OFFSET ?
                """,
                (r, n) ->
                        new InboundStatistics.InboundItem(
                                r.getString("inbound_no"),
                                r.getString("tracking_no"),
                                time(r, "arrived_at"),
                                r.getString("package_status"),
                                r.getString("company_id"),
                                r.getString("company_name")),
                limit,
                offset);
    }

    public String number(String kind, LocalDate day) {
        db.update(
                """
                INSERT INTO inbound_daily_sequence(kind,business_day,last_no) VALUES(?,?,0)
                ON DUPLICATE KEY UPDATE last_no=last_no
                """,
                kind,
                day);
        if (db.update(
                        "UPDATE inbound_daily_sequence SET last_no=last_no+1 WHERE kind=? AND"
                                + " business_day=? AND last_no<999999",
                        kind,
                        day)
                != 1) throw ApiException.unavailable("当日编号已用尽");
        int n =
                db.queryForObject(
                        "SELECT last_no FROM inbound_daily_sequence WHERE kind=? AND"
                                + " business_day=?",
                        Integer.class,
                        kind,
                        day);
        return kind
                + day.format(DateTimeFormatter.BASIC_ISO_DATE)
                + String.format(Locale.ROOT, "%06d", n);
    }

    public String insert(
            String no,
            String company,
            String tracking,
            String name,
            String phone,
            String location,
            String code,
            LocalDateTime now,
            String actor,
            String previous) {
        db.update(
                """
                INSERT INTO inbound_record(inbound_no,company_id,tracking_no,receiver_name,receiver_phone,
                  location_code,pickup_code,arrived_at,inbound_operator_id,previous_inbound_id)
                VALUES(?,?,?,?,?,?,?,?,?,?)
                """,
                no,
                company,
                tracking,
                name,
                phone,
                location,
                code,
                now,
                actor,
                previous);
        String id = db.queryForObject("SELECT LAST_INSERT_ID()", String.class);
        db.update("INSERT INTO package_account_link(inbound_id) VALUES (?)", id);
        return id;
    }

    public void assign(String id, String student, String method, LocalDateTime now, String by) {
        db.update(
                "UPDATE package_account_link SET account_id=?,link_method=?,linked_at=?,linked_by=?"
                        + " WHERE inbound_id=?",
                student,
                student == null ? null : method,
                student == null ? null : now,
                student == null ? null : by,
                id);
    }

    public void confirm(String id, boolean duplicate, String actor, LocalDateTime time) {
        db.update(
                "INSERT INTO"
                    + " inbound_duplicate_confirmation(inbound_id,is_duplicate,confirmed_by,confirmed_at)"
                    + " VALUES(?,?,?,?)",
                id,
                duplicate,
                actor,
                time);
    }

    public void advance(Parcel p, String status) {
        int changed =
                db.update(
                        """
                        UPDATE inbound_record SET package_status=?,version=version+1
                        WHERE inbound_id=? AND version=? AND package_status=?
                        """,
                        status,
                        p.id,
                        p.row.version(),
                        p.row.packageStatus());
        if (changed != 1) throw ApiException.conflict("包裹已变更，请刷新");
    }

    public void start(
            String id,
            String no,
            String request,
            String reason,
            String detail,
            String destination,
            LocalDateTime time,
            String actor) {
        db.update(
                """
                INSERT INTO return_record(inbound_id,return_no,refusal_request_no,return_source,return_reason,
                  reason_detail,return_destination,started_at,started_by) VALUES(?,?,?,?,?,?,?,?,?)
                """,
                id,
                no,
                request,
                request == null ? "人工异常" : "学生拒收",
                reason,
                detail,
                destination,
                time,
                actor);
    }

    public void finish(String id, LocalDateTime now, String actor) {
        if (db.update(
                        "UPDATE return_record SET completed_at=?,handler_id=? WHERE return_id=? AND"
                                + " completed_at IS NULL",
                        now,
                        actor,
                        id)
                != 1) throw ApiException.conflict("退件状态已变化");
    }

    public void edit(Parcel p, String field, String value) {
        String sql =
                switch (field) {
                    case "trackingNo" ->
                            "UPDATE inbound_record SET tracking_no=? WHERE inbound_id=?";
                    case "locationCode" ->
                            "UPDATE inbound_record SET location_code=? WHERE inbound_id=?";
                    case "receiverName" ->
                            "UPDATE inbound_record SET receiver_name=? WHERE inbound_id=?";
                    case "receiverPhone" ->
                            "UPDATE inbound_record SET receiver_phone=? WHERE inbound_id=?";
                    case "returnReason" ->
                            "UPDATE return_record SET return_reason=? WHERE inbound_id=?";
                    case "returnDestination" ->
                            "UPDATE return_record SET return_destination=? WHERE inbound_id=?";
                    case "reasonDetail" ->
                            "UPDATE return_record SET reason_detail=? WHERE inbound_id=?";
                    default -> throw ApiException.invalid("field", "不支持该字段");
                };
        if (db.update(sql, value, p.id) != 1) throw ApiException.conflict("更正对象已变化");
    }

    public String audit(
            Parcel p,
            boolean ret,
            String field,
            String before,
            String after,
            String owner,
            String reason,
            String note,
            String actor,
            LocalDateTime time) {
        boolean transfer = !Objects.equals(p.account, owner);
        db.update(
                """
                INSERT INTO record_correction(target_inbound_id,target_return_id,field_name,before_content,
                after_content,previous_account_id,new_account_id,reason,note,operator_id,corrected_at)
                VALUES(?,?,?,?,?,?,?,?,?,?,?)
                """,
                ret ? null : p.id,
                ret ? p.returnId : null,
                field,
                before,
                after,
                transfer ? p.account : null,
                transfer ? owner : null,
                reason,
                note,
                actor,
                time);
        return db.queryForObject("SELECT LAST_INSERT_ID()", String.class);
    }

    public void ended(String id, String request) {
        if (request == null
                || request.isBlank()
                || db.update(
                                "UPDATE record_correction SET ended_request_no=? WHERE"
                                        + " correction_id=?",
                                request,
                                id)
                        != 1) throw ApiException.conflict("未能关联原拒收申请");
    }

    public String reserve(String actor, String op, String key, byte[] hash) {
        db.update(
                """
                INSERT INTO inbound_submission(operator_id,operation,submission_id,fingerprint) VALUES(?,?,?,?)
                ON DUPLICATE KEY UPDATE submission_id=submission_id
                """,
                actor,
                op,
                key,
                hash);
        return db.queryForObject(
                """
                SELECT fingerprint,receipt FROM inbound_submission
                WHERE operator_id=? AND operation=? AND submission_id=? FOR UPDATE
                """,
                (rs, n) -> {
                    if (!Arrays.equals(hash, rs.getBytes(1)))
                        throw ApiException.conflict("提交标识已用于其他内容");
                    return rs.getString(2);
                },
                actor,
                op,
                key);
    }

    public void save(String actor, String op, String key, String json) {
        if (db.update(
                        "UPDATE inbound_submission SET receipt=? WHERE operator_id=? AND"
                                + " operation=? AND submission_id=?",
                        json,
                        actor,
                        op,
                        key)
                != 1) throw ApiException.unavailable("保存办理回执失败");
    }
}
