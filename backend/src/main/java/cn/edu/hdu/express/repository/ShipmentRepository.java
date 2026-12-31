package cn.edu.hdu.express.repository;

import cn.edu.hdu.express.common.exception.ApiException;
import cn.edu.hdu.express.dto.response.ShipmentResponses.CorrectionItem;
import cn.edu.hdu.express.service.ShipmentStatistics;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Repository
public class ShipmentRepository {
    private static final DateTimeFormatter BIZ_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final ZoneOffset SHANGHAI = ZoneOffset.ofHours(8);

    private final JdbcTemplate db;

    public ShipmentRepository(JdbcTemplate db) {
        this.db = db;
    }

    public record ShipmentRow(
            String applicationId,
            String applicationNo,
            String submitToken,
            String applicantAccountId,
            String applicantAccountNo,
            String shipmentStatus,
            String senderName,
            String senderPhone,
            String recipientName,
            String recipientPhone,
            String recipientAddress,
            String itemDescription,
            OffsetDateTime submittedAt,
            String acceptedByAccountId,
            String acceptedByAccountNo,
            OffsetDateTime acceptedAt,
            String companyId,
            String companyName,
            String trackingNo,
            String dispatchedByAccountId,
            String dispatchedByAccountNo,
            OffsetDateTime dispatchedAt,
            String cancelMethod,
            String cancelledByAccountId,
            String cancelledByAccountNo,
            OffsetDateTime cancelledAt,
            String cancelReason) {}

    public record CorrectionRow(
            String correctionId,
            String correctionType,
            String statusAtCorrection,
            String correctionReason,
            String correctionNote,
            String correctedByAccountNo,
            OffsetDateTime correctedAt) {}

    public record PageResult(List<ShipmentRow> rows, long total) {}

    private static final String FROM_CLAUSE =
            """
            FROM shipment_application s
            JOIN account app ON app.account_id = s.applicant_account_id
            LEFT JOIN account acc ON acc.account_id = s.accepted_by_account_id
            LEFT JOIN courier_company cc ON cc.company_id = s.company_id
            LEFT JOIN account disp ON disp.account_id = s.dispatched_by_account_id
            LEFT JOIN account canc ON canc.account_id = s.cancelled_by_account_id
            """;

    private static final String SELECT_COLUMNS =
            """
            SELECT s.application_id, s.application_no, s.submit_token, s.applicant_account_id,
                   app.account_no AS applicant_account_no, s.shipment_status,
                   s.sender_name, s.sender_phone, s.recipient_name, s.recipient_phone,
                   s.recipient_address, s.item_description, s.submitted_at,
                   s.accepted_by_account_id, acc.account_no AS accepted_by_account_no, s.accepted_at,
                   s.company_id, cc.company_name, s.tracking_no,
                   s.dispatched_by_account_id, disp.account_no AS dispatched_by_account_no, s.dispatched_at,
                   s.cancel_method, s.cancelled_by_account_id, canc.account_no AS cancelled_by_account_no,
                   s.cancelled_at, s.cancel_reason
            """
                    + FROM_CLAUSE;

    private static OffsetDateTime time(ResultSet rs, String column) throws SQLException {
        var value = rs.getObject(column, LocalDateTime.class);
        return value == null ? null : value.atOffset(SHANGHAI);
    }

    private static ShipmentRow mapRow(ResultSet rs, int index) throws SQLException {
        return new ShipmentRow(
                rs.getString("application_id"),
                rs.getString("application_no"),
                rs.getString("submit_token"),
                rs.getString("applicant_account_id"),
                rs.getString("applicant_account_no"),
                rs.getString("shipment_status"),
                rs.getString("sender_name"),
                rs.getString("sender_phone"),
                rs.getString("recipient_name"),
                rs.getString("recipient_phone"),
                rs.getString("recipient_address"),
                rs.getString("item_description"),
                time(rs, "submitted_at"),
                rs.getString("accepted_by_account_id"),
                rs.getString("accepted_by_account_no"),
                time(rs, "accepted_at"),
                rs.getString("company_id"),
                rs.getString("company_name"),
                rs.getString("tracking_no"),
                rs.getString("dispatched_by_account_id"),
                rs.getString("dispatched_by_account_no"),
                time(rs, "dispatched_at"),
                rs.getString("cancel_method"),
                rs.getString("cancelled_by_account_id"),
                rs.getString("cancelled_by_account_no"),
                time(rs, "cancelled_at"),
                rs.getString("cancel_reason"));
    }

    public String nextApplicationNo(LocalDate bizDate) {
        String dateText = bizDate.format(BIZ_DATE);
        db.update(
                "INSERT INTO shipment_no_seq (biz_date, current_seq) VALUES (?, LAST_INSERT_ID(1)) "
                        + "ON DUPLICATE KEY UPDATE current_seq = LAST_INSERT_ID(current_seq + 1)",
                dateText);
        Long seq = db.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        if (seq == null || seq < 1 || seq > 999999) {
            throw ApiException.unavailable("当日寄件申请编号已达上限，请稍后再试");
        }
        return String.format("JJ%s%06d", dateText, seq);
    }

    public String insertApplication(
            String applicationNo,
            String submitToken,
            String applicantAccountId,
            String senderName,
            String senderPhone,
            String recipientName,
            String recipientPhone,
            String recipientAddress,
            String itemDescription,
            LocalDateTime submittedAt) {
        var key = new GeneratedKeyHolder();
        db.update(
                con -> {
                    var ps =
                            con.prepareStatement(
                                    """
                                    INSERT INTO shipment_application (
                                        application_no, submit_token, applicant_account_id, shipment_status,
                                        sender_name, sender_phone, recipient_name, recipient_phone,
                                        recipient_address, item_description, submitted_at
                                    ) VALUES (?, ?, CAST(? AS UNSIGNED), 'PENDING_ACCEPTANCE', ?, ?, ?, ?, ?, ?, ?)
                                    """,
                                    Statement.RETURN_GENERATED_KEYS);
                    ps.setString(1, applicationNo);
                    ps.setString(2, submitToken);
                    ps.setString(3, applicantAccountId);
                    ps.setString(4, senderName);
                    ps.setString(5, senderPhone);
                    ps.setString(6, recipientName);
                    ps.setString(7, recipientPhone);
                    ps.setString(8, recipientAddress);
                    ps.setString(9, itemDescription);
                    ps.setObject(10, submittedAt);
                    return ps;
                },
                key);
        return key.getKey().toString();
    }

    public Optional<ShipmentRow> findByApplicantAndToken(String applicantAccountId, String submitToken) {
        return db.query(
                        SELECT_COLUMNS
                                + " WHERE s.applicant_account_id = CAST(? AS UNSIGNED) AND s.submit_token = ?",
                        ShipmentRepository::mapRow,
                        applicantAccountId,
                        submitToken)
                .stream()
                .findFirst();
    }

    public Optional<ShipmentRow> findByNo(String applicationNo, boolean lock) {
        String sql =
                SELECT_COLUMNS
                        + " WHERE s.application_no = ?"
                        + (lock ? " FOR UPDATE OF s" : "");
        return db.query(sql, ShipmentRepository::mapRow, applicationNo).stream().findFirst();
    }

    public PageResult search(
            String applicantAccountId,
            String status,
            LocalDateTime start,
            LocalDateTime endExclusive,
            String keyword,
            int page,
            int size) {
        var where = new StringBuilder(" WHERE 1=1");
        var params = new ArrayList<Object>();
        if (applicantAccountId != null) {
            where.append(" AND s.applicant_account_id = CAST(? AS UNSIGNED)");
            params.add(applicantAccountId);
        }
        if (status != null) {
            where.append(" AND s.shipment_status = ?");
            params.add(status);
        }
        if (start != null && endExclusive != null) {
            where.append(" AND s.submitted_at >= ? AND s.submitted_at < ?");
            params.add(start);
            params.add(endExclusive);
        }
        if (keyword != null) {
            String escaped = escapeLike(keyword.toUpperCase(Locale.ROOT));
            String pattern = "%" + escaped + "%";
            where.append(
                    " AND (s.application_no LIKE ? ESCAPE '\\\\' OR s.tracking_no LIKE ? ESCAPE '\\\\')");
            params.add(pattern);
            params.add(pattern);
        }

        Long total =
                db.queryForObject(
                        "SELECT COUNT(*) FROM shipment_application s" + where,
                        Long.class,
                        params.toArray());
        long count = total == null ? 0L : total;
        if (count == 0L) {
            return new PageResult(List.of(), 0L);
        }

        var pageParams = new ArrayList<Object>(params);
        pageParams.add(size);
        pageParams.add((long) (page - 1) * size);
        var rows =
                db.query(
                        SELECT_COLUMNS
                                + where
                                + " ORDER BY s.submitted_at DESC, s.application_no ASC LIMIT ? OFFSET ?",
                        ShipmentRepository::mapRow,
                        pageParams.toArray());
        return new PageResult(rows, count);
    }

    public int accept(String applicationId, String staffAccountId, LocalDateTime acceptedAt) {
        return db.update(
                """
                UPDATE shipment_application
                SET shipment_status = 'ACCEPTED',
                    accepted_by_account_id = CAST(? AS UNSIGNED),
                    accepted_at = ?
                WHERE application_id = CAST(? AS UNSIGNED)
                  AND shipment_status = 'PENDING_ACCEPTANCE'
                """,
                staffAccountId,
                acceptedAt,
                applicationId);
    }

    public int dispatch(
            String applicationId,
            String companyId,
            String trackingNo,
            String staffAccountId,
            LocalDateTime dispatchedAt) {
        return db.update(
                """
                UPDATE shipment_application
                SET shipment_status = 'DISPATCHED',
                    company_id = CAST(? AS UNSIGNED),
                    tracking_no = ?,
                    dispatched_by_account_id = CAST(? AS UNSIGNED),
                    dispatched_at = ?
                WHERE application_id = CAST(? AS UNSIGNED)
                  AND shipment_status = 'ACCEPTED'
                """,
                companyId,
                trackingNo,
                staffAccountId,
                dispatchedAt,
                applicationId);
    }

    public int cancelByStudent(
            String applicationId, String studentAccountId, LocalDateTime cancelledAt) {
        return db.update(
                """
                UPDATE shipment_application
                SET shipment_status = 'CANCELLED',
                    cancel_method = 'STUDENT_CANCEL',
                    cancelled_by_account_id = CAST(? AS UNSIGNED),
                    cancelled_at = ?,
                    cancel_reason = NULL
                WHERE application_id = CAST(? AS UNSIGNED)
                  AND applicant_account_id = CAST(? AS UNSIGNED)
                  AND shipment_status = 'PENDING_ACCEPTANCE'
                """,
                studentAccountId,
                cancelledAt,
                applicationId,
                studentAccountId);
    }

    public int cancelByStaff(
            String applicationId,
            String staffAccountId,
            LocalDateTime cancelledAt,
            String cancelReason) {
        return db.update(
                """
                UPDATE shipment_application
                SET shipment_status = 'CANCELLED',
                    cancel_method = 'STAFF_CANCEL',
                    cancelled_by_account_id = CAST(? AS UNSIGNED),
                    cancelled_at = ?,
                    cancel_reason = ?
                WHERE application_id = CAST(? AS UNSIGNED)
                  AND shipment_status = 'ACCEPTED'
                """,
                staffAccountId,
                cancelledAt,
                cancelReason,
                applicationId);
    }

    public int updateEditableFields(
            String applicationId,
            String senderName,
            String senderPhone,
            String recipientName,
            String recipientPhone,
            String recipientAddress,
            String itemDescription) {
        return db.update(
                """
                UPDATE shipment_application
                SET sender_name = ?,
                    sender_phone = ?,
                    recipient_name = ?,
                    recipient_phone = ?,
                    recipient_address = ?,
                    item_description = ?
                WHERE application_id = CAST(? AS UNSIGNED)
                  AND shipment_status IN ('PENDING_ACCEPTANCE', 'ACCEPTED')
                """,
                senderName,
                senderPhone,
                recipientName,
                recipientPhone,
                recipientAddress,
                itemDescription,
                applicationId);
    }

    public String insertCorrection(
            String applicationId,
            String correctionType,
            String statusAtCorrection,
            String correctionReason,
            String correctionNote,
            String operatorAccountId,
            LocalDateTime correctedAt) {
        var key = new GeneratedKeyHolder();
        db.update(
                con -> {
                    var ps =
                            con.prepareStatement(
                                    """
                                    INSERT INTO shipment_correction (
                                        application_id, correction_type, status_at_correction,
                                        correction_reason, correction_note, corrected_by_account_id, corrected_at
                                    ) VALUES (CAST(? AS UNSIGNED), ?, ?, ?, ?, CAST(? AS UNSIGNED), ?)
                                    """,
                                    Statement.RETURN_GENERATED_KEYS);
                    ps.setString(1, applicationId);
                    ps.setString(2, correctionType);
                    ps.setString(3, statusAtCorrection);
                    ps.setString(4, correctionReason);
                    ps.setString(5, correctionNote);
                    ps.setString(6, operatorAccountId);
                    ps.setObject(7, correctedAt);
                    return ps;
                },
                key);
        return key.getKey().toString();
    }

    public void insertCorrectionItems(String correctionId, List<CorrectionItem> items) {
        for (var item : items) {
            db.update(
                    """
                    INSERT INTO shipment_correction_item (correction_id, field_code, old_value, new_value)
                    VALUES (CAST(? AS UNSIGNED), ?, ?, ?)
                    """,
                    correctionId,
                    item.fieldCode(),
                    item.oldValue(),
                    item.newValue());
        }
    }

    public List<CorrectionRow> corrections(String applicationId) {
        return db.query(
                """
                SELECT c.correction_id, c.correction_type, c.status_at_correction,
                       c.correction_reason, c.correction_note, a.account_no AS corrected_by, c.corrected_at
                FROM shipment_correction c
                JOIN account a ON a.account_id = c.corrected_by_account_id
                WHERE c.application_id = CAST(? AS UNSIGNED)
                ORDER BY c.corrected_at DESC, c.correction_id DESC
                """,
                (rs, index) ->
                        new CorrectionRow(
                                rs.getString("correction_id"),
                                rs.getString("correction_type"),
                                rs.getString("status_at_correction"),
                                rs.getString("correction_reason"),
                                rs.getString("correction_note"),
                                rs.getString("corrected_by"),
                                time(rs, "corrected_at")),
                applicationId);
    }

    public Map<String, List<CorrectionItem>> correctionItemsByApplication(String applicationId) {
        var result = new LinkedHashMap<String, List<CorrectionItem>>();
        db.query(
                """
                SELECT i.correction_id, i.field_code, i.old_value, i.new_value
                FROM shipment_correction_item i
                JOIN shipment_correction c ON c.correction_id = i.correction_id
                WHERE c.application_id = CAST(? AS UNSIGNED)
                ORDER BY i.item_id ASC
                """,
                rs -> {
                    String corrId = rs.getString("correction_id");
                    result.computeIfAbsent(corrId, k -> new ArrayList<>())
                            .add(
                                    new CorrectionItem(
                                            rs.getString("field_code"),
                                            rs.getString("old_value"),
                                            rs.getString("new_value")));
                },
                applicationId);
        return result;
    }

    public boolean referencesCompany(String companyId) {
        return !db.queryForList(
                        "SELECT 1 FROM shipment_application WHERE company_id = CAST(? AS UNSIGNED) LIMIT 1",
                        companyId)
                .isEmpty();
    }

    public long countDispatched(LocalDateTime start, LocalDateTime endExclusive) {
        Long value =
                db.queryForObject(
                        """
                        SELECT COUNT(*) FROM shipment_application
                        WHERE shipment_status = 'DISPATCHED'
                          AND dispatched_at >= ? AND dispatched_at < ?
                        """,
                        Long.class,
                        start,
                        endExclusive);
        return value == null ? 0L : value;
    }

    public long countCancelled(LocalDateTime start, LocalDateTime endExclusive) {
        Long value =
                db.queryForObject(
                        """
                        SELECT COUNT(*) FROM shipment_application
                        WHERE shipment_status = 'CANCELLED'
                          AND cancelled_at >= ? AND cancelled_at < ?
                        """,
                        Long.class,
                        start,
                        endExclusive);
        return value == null ? 0L : value;
    }

    public List<ShipmentStatistics.DispatchedItem> dispatchedDetails(
            LocalDateTime start, LocalDateTime endExclusive) {
        return dispatchedDetails(start, endExclusive, Integer.MAX_VALUE, 0);
    }

    public List<ShipmentStatistics.DispatchedItem> dispatchedDetails(
            LocalDateTime start, LocalDateTime endExclusive, int limit, long offset) {
        return db.query(
                """
                SELECT s.application_no, s.tracking_no, s.dispatched_at, s.shipment_status,
                       s.company_id, cc.company_name
                FROM shipment_application s
                LEFT JOIN courier_company cc ON cc.company_id = s.company_id
                WHERE s.shipment_status = 'DISPATCHED'
                  AND s.dispatched_at >= ? AND s.dispatched_at < ?
                ORDER BY s.dispatched_at DESC, s.application_no ASC LIMIT ? OFFSET ?
                """,
                (rs, index) ->
                        new ShipmentStatistics.DispatchedItem(
                                rs.getString("application_no"),
                                rs.getString("tracking_no"),
                                "DISPATCHED",
                                time(rs, "dispatched_at"),
                                rs.getString("shipment_status"),
                                rs.getString("company_id"),
                                rs.getString("company_name")),
                start,
                endExclusive,
                limit,
                offset);
    }

    public List<ShipmentStatistics.CancelledItem> cancelledDetails(
            LocalDateTime start, LocalDateTime endExclusive) {
        return cancelledDetails(start, endExclusive, Integer.MAX_VALUE, 0);
    }

    public List<ShipmentStatistics.CancelledItem> cancelledDetails(
            LocalDateTime start, LocalDateTime endExclusive, int limit, long offset) {
        return db.query(
                """
                SELECT s.application_no, s.cancel_method, s.cancelled_at, s.shipment_status
                FROM shipment_application s
                WHERE s.shipment_status = 'CANCELLED'
                  AND s.cancelled_at >= ? AND s.cancelled_at < ?
                ORDER BY s.cancelled_at DESC, s.application_no ASC LIMIT ? OFFSET ?
                """,
                (rs, index) ->
                        new ShipmentStatistics.CancelledItem(
                                rs.getString("application_no"),
                                "CANCELLED",
                                rs.getString("cancel_method"),
                                time(rs, "cancelled_at"),
                                rs.getString("shipment_status")),
                start,
                endExclusive,
                limit,
                offset);
    }

    private static String escapeLike(String raw) {
        return raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
