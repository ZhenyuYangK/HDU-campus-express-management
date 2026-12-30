package cn.edu.hdu.express.repository;

import cn.edu.hdu.express.dto.response.InboundResponses.Refusal;
import cn.edu.hdu.express.dto.response.StudentParcel;
import cn.edu.hdu.express.service.StudentParcelPort;
import cn.edu.hdu.express.service.StudentStatistics;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.*;
import java.util.List;

import static cn.edu.hdu.express.common.exception.ApiException.*;

@Repository
public class StudentRepository {
    private final JdbcTemplate db;

    public StudentRepository(JdbcTemplate db) { this.db = db; }

    private static OffsetDateTime time(ResultSet r, String name) throws SQLException {
        var value = r.getObject(name, LocalDateTime.class);
        return value == null ? null : value.atOffset(ZoneOffset.ofHours(8));
    }

    private static final String OWNED = """
            FROM package_account_link l JOIN inbound_record i USING(inbound_id)
            JOIN courier_company c ON c.company_id=i.company_id
            """;

    public long count(String id, String status) {
        return db.queryForObject("SELECT COUNT(*) " + OWNED
                + " WHERE l.account_id=? AND (? IS NULL OR i.package_status=?)",
                Long.class, id, status, status);
    }

    public List<StudentParcel.Summary> list(String id, String status, int size, long offset) {
        return db.query("""
                SELECT i.inbound_no,c.company_name,i.tracking_no,
                    i.package_status,i.arrived_at,i.version
                """ + OWNED + """
                WHERE l.account_id=? AND (? IS NULL OR i.package_status=?)
                ORDER BY i.arrived_at DESC,i.inbound_id DESC LIMIT ? OFFSET ?
                """, (r,n) -> new StudentParcel.Summary(r.getString(1), r.getString(2),
                r.getString(3), r.getString(4), time(r,"arrived_at"), r.getLong(6)),
                id, status, status, size, offset);
    }

    public StudentParcel detail(String id, String no) {
        if (no == null || !no.matches("RK[0-9]{14}")) throw invalid("inboundNo", "入库编号格式错误");
        return db.query("""
                SELECT i.inbound_no,c.company_name,i.tracking_no,i.package_status,i.arrived_at,i.version,
                    IF(CHAR_LENGTH(i.receiver_name)=1,'*',CONCAT(LEFT(i.receiver_name,1),'*')) masked,
                    IF(i.package_status='PENDING_PICKUP',i.location_code,NULL) location_code,
                    IF(i.package_status='PENDING_PICKUP',i.pickup_code,NULL) pickup_code,
                    p.picked_up_at,f.request_no,f.handling_status,f.reason,f.requested_at,f.withdrawn_at,
                    t.started_at,t.completed_at,t.return_no
                """ + OWNED + """
                LEFT JOIN pickup_record p ON p.inbound_id=i.inbound_id AND p.student_id=l.account_id
                LEFT JOIN refusal_request f ON f.inbound_id=i.inbound_id AND f.student_id=l.account_id
                LEFT JOIN return_record t ON t.inbound_id=i.inbound_id
                WHERE l.account_id=? AND i.inbound_no=? ORDER BY f.submitted_version DESC
                """, r -> {
                    if (!r.next()) throw missing("包裹不存在或已变更归属");
                    // 同一次查询按版本倒序，首行记录最新申请，其余行只提取本人历史。
                    List<Refusal> previous = new java.util.ArrayList<>();
                    var parcel = new StudentParcel(
                            r.getString("inbound_no"), r.getString("company_name"), r.getString("tracking_no"),
                            r.getString("package_status"), time(r,"arrived_at"), r.getLong("version"),
                            r.getString("masked"), r.getString("location_code"), r.getString("pickup_code"),
                            time(r,"picked_up_at"), r.getString("request_no"), r.getString("handling_status"),
                            r.getString("reason"), time(r,"requested_at"), time(r,"withdrawn_at"),
                            time(r,"started_at"), time(r,"completed_at"), r.getString("return_no"), previous);
                    while (r.next()) previous.add(refusal(r));
                    return parcel;
                }, id, no);
    }

    private static Refusal refusal(ResultSet r) throws SQLException {
        return new Refusal(r.getString("request_no"),r.getString("handling_status"),
                time(r,"requested_at"),time(r,"withdrawn_at"),r.getString("reason"));
    }

    public StudentParcelPort.History history(String inbound) {
        var rows = db.query("""
                SELECT * FROM refusal_request WHERE inbound_id=? ORDER BY submitted_version DESC
                """, (r,n) -> refusal(r), inbound);
        var pickup = db.query("SELECT picked_up_at FROM pickup_record WHERE inbound_id=?",
                (r,n) -> time(r,"picked_up_at"),inbound);
        return new StudentParcelPort.History(rows,pickup.isEmpty() ? null : pickup.getFirst());
    }

    public record Attempt(int failures, LocalDateTime until) {}

    public Attempt attempt(String id) {
        return db.query("SELECT failures,paused_until FROM pickup_attempt WHERE student_id=? FOR UPDATE",
                (r,n) -> new Attempt(r.getInt(1),r.getObject(2,LocalDateTime.class)),id)
                .stream().findFirst().orElse(new Attempt(0,null));
    }

    public void failed(String id, int count, LocalDateTime until) {
        db.update("""
                INSERT INTO pickup_attempt(student_id,failures,paused_until) VALUES(?,?,?)
                ON DUPLICATE KEY UPDATE failures=?,paused_until=?
                """,id,count,until,count,until);
    }

    public String submitted(String id, String submission) {
        return db.queryForList("""
                SELECT i.inbound_no FROM pickup_record p JOIN inbound_record i USING(inbound_id)
                WHERE p.student_id=? AND p.submission_id=?
                """, String.class, id, submission).stream().findFirst().orElse(null);
    }

    public String openInbound(String code) {
        return db.queryForList("""
                SELECT inbound_no FROM inbound_record WHERE pickup_code=? AND open_guard=1
                """, String.class, code).stream().findFirst().orElse(null);
    }

    public void picked(String inbound, String id, long version, LocalDateTime now, String submission) {
        db.update("DELETE FROM pickup_attempt WHERE student_id=?",id);
        db.update("""
                INSERT INTO pickup_record(inbound_id,student_id,picked_up_at,submitted_version,submission_id)
                VALUES(?,?,?,?,?)
                """,inbound,id,now,version,submission);
    }

    public boolean pickedBefore(String inbound, String id, long version) {
        return !db.queryForList("""
                SELECT 1 FROM pickup_record WHERE inbound_id=? AND student_id=? AND submitted_version=?
                """,inbound,id,version).isEmpty();
    }

    public void refuse(String inbound, String id, long version, String reason, LocalDateTime now) {
        db.update("""
                INSERT INTO refusal_request(request_no,inbound_id,student_id,submitted_version,
                    reason,requested_at,handling_status)
                VALUES(REPLACE(UUID(),'-',''),?,?,?,?,?,'PENDING_RETURN')
                """,inbound,id,version,reason,now);
    }

    public boolean refusedBefore(String inbound, String id, long version) {
        return !db.queryForList("""
                SELECT 1 FROM refusal_request WHERE inbound_id=? AND student_id=? AND submitted_version=?
                """,inbound,id,version).isEmpty();
    }

    public boolean withdrawnBefore(String inbound, String id, String request, long version) {
        return !db.queryForList("""
                SELECT 1 FROM refusal_request WHERE inbound_id=? AND student_id=? AND request_no=?
                    AND withdrawn_version=?
                """,inbound,id,request,version).isEmpty();
    }

    public void withdraw(String inbound, String id, String request, long version, LocalDateTime now) {
        check(db.update("""
                UPDATE refusal_request SET handling_status='WITHDRAWN',withdrawn_at=?,withdrawn_version=?
                WHERE inbound_id=? AND student_id=? AND request_no=? AND handling_status='PENDING_RETURN'
                """,now,version,inbound,id,request));
    }

    public void advance(String inbound, String id, String request, String from, String to) {
        check(db.update("""
                UPDATE refusal_request f JOIN package_account_link l USING(inbound_id)
                JOIN inbound_record i USING(inbound_id)
                SET f.handling_status=?
                WHERE f.inbound_id=? AND f.student_id=? AND f.request_no=? AND f.handling_status=?
                    AND l.account_id=f.student_id AND i.package_status=?
                """,to,inbound,id,request,from,to));
    }

    public String end(String inbound, String id, String correction, String operator, LocalDateTime now) {
        check(db.update("""
                UPDATE refusal_request SET handling_status='ENDED_BY_CORRECTION',
                    correction_id=?,ended_by=?,ended_at=?
                WHERE inbound_id=? AND student_id=? AND handling_status='PENDING_RETURN'
                """,correction,operator,now,inbound,id));
        return db.queryForObject("SELECT request_no FROM refusal_request WHERE correction_id=?",
                String.class,correction);
    }

    private static void check(int rows) {
        if (rows != 1) throw conflict("拒收申请已变化，请刷新");
    }

    public long pickups(LocalDateTime start, LocalDateTime end) {
        return db.queryForObject(
                "SELECT COUNT(*) FROM pickup_record WHERE picked_up_at>=? AND picked_up_at<?",
                Long.class, start, end);
    }

    public long effectiveRefusals(LocalDateTime start, LocalDateTime end) {
        return db.queryForObject("""
                SELECT COUNT(*) FROM refusal_request
                WHERE requested_at>=? AND requested_at<?
                  AND handling_status NOT IN ('WITHDRAWN','ENDED_BY_CORRECTION')
                """, Long.class, start, end);
    }

    public List<StudentStatistics.PickupItem> pickupDetails(
            LocalDateTime start, LocalDateTime end, int limit, long offset) {
        return db.query("""
                SELECT i.inbound_no,i.tracking_no,p.picked_up_at,i.package_status,i.company_id,
                       c.company_name
                FROM pickup_record p
                JOIN inbound_record i USING(inbound_id)
                JOIN courier_company c ON c.company_id=i.company_id
                WHERE p.picked_up_at>=? AND p.picked_up_at<?
                ORDER BY p.picked_up_at DESC,i.inbound_no ASC LIMIT ? OFFSET ?
                """, (r,n) -> new StudentStatistics.PickupItem(
                r.getString("inbound_no"), r.getString("tracking_no"), time(r,"picked_up_at"),
                r.getString("package_status"), r.getString("company_id"), r.getString("company_name")),
                start, end, limit, offset);
    }

    public List<StudentStatistics.RefusalItem> refusalDetails(
            LocalDateTime start, LocalDateTime end, int limit, long offset) {
        return db.query("""
                SELECT f.request_no,i.tracking_no,f.requested_at,f.handling_status,i.company_id,
                       c.company_name
                FROM refusal_request f
                JOIN inbound_record i USING(inbound_id)
                JOIN courier_company c ON c.company_id=i.company_id
                WHERE f.requested_at>=? AND f.requested_at<?
                  AND f.handling_status NOT IN ('WITHDRAWN','ENDED_BY_CORRECTION')
                ORDER BY f.requested_at DESC,f.request_no ASC LIMIT ? OFFSET ?
                """, (r,n) -> new StudentStatistics.RefusalItem(
                r.getString("request_no"), r.getString("tracking_no"), time(r,"requested_at"),
                r.getString("handling_status"), r.getString("company_id"),
                r.getString("company_name")),
                start, end, limit, offset);
    }
}
