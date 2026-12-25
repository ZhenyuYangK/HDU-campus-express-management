package cn.edu.hdu.express.service;

import static cn.edu.hdu.express.common.exception.ApiException.*;
import static cn.edu.hdu.express.service.ShipmentRules.*;

import cn.edu.hdu.express.common.validation.Inputs;
import cn.edu.hdu.express.dto.request.ShipmentRequests.*;
import cn.edu.hdu.express.dto.response.ShipmentResponses.*;
import cn.edu.hdu.express.entity.Account;
import cn.edu.hdu.express.entity.Role;
import cn.edu.hdu.express.repository.ReferenceRepository;
import cn.edu.hdu.express.repository.ShipmentRepository;
import cn.edu.hdu.express.repository.ShipmentRepository.ShipmentRow;
import cn.edu.hdu.express.service.SessionAccess.Principal;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

@Service
public class ShipmentService {
    private static final ZoneOffset SHANGHAI = ZoneOffset.ofHours(8);

    private final ShipmentRepository shipments;
    private final ReferenceRepository references;
    private final SessionAccess sessions;
    private final Clock clock;
    private final TransactionTemplate writeTx;
    private final TransactionTemplate readTx;

    public ShipmentService(
            ShipmentRepository shipments,
            ReferenceRepository references,
            SessionAccess sessions,
            Clock clock,
            PlatformTransactionManager txManager) {
        this.shipments = shipments;
        this.references = references;
        this.sessions = sessions;
        this.clock = clock;
        this.writeTx = new TransactionTemplate(txManager);
        this.writeTx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        this.readTx = new TransactionTemplate(txManager);
        this.readTx.setReadOnly(true);
    }

    @Transactional(readOnly = true)
    public Options options(Principal principal) {
        sessions.require(principal, false, false, Role.staff);
        return new Options(references.companies());
    }

    public SubmitResult submit(Principal principal, Submit input) {
        Account student = sessions.require(principal, false, false, Role.student);
        if (input == null) throw invalid("body", "请填写寄件申请资料");
        String token = submitToken(input.submitToken());
        String senderName = Inputs.name(input.senderName(), "senderName");
        String senderPhone = Inputs.phone(input.senderPhone(), "senderPhone");
        String recipientName = Inputs.name(input.recipientName(), "recipientName");
        String recipientPhone = Inputs.phone(input.recipientPhone(), "recipientPhone");
        String recipientAddress = requiredText(input.recipientAddress(), "recipientAddress", 200);
        String itemDescription = requiredText(input.itemDescription(), "itemDescription", 200);

        // Pre-check idempotency before opening a write transaction or allocating a sequence number.
        var existing = readExisting(student.id(), token);
        if (existing != null) {
            return new SubmitResult(existing, false);
        }

        try {
            Detail created =
                    writeTx.execute(
                            status -> {
                                Account current =
                                        sessions.require(principal, false, false, Role.student);
                                var dup = shipments.findByApplicantAndToken(current.id(), token);
                                if (dup.isPresent()) {
                                    return null;
                                }
                                LocalDateTime now = nowShanghai();
                                String appNo = shipments.nextApplicationNo(now.toLocalDate());
                                shipments.insertApplication(
                                        appNo,
                                        token,
                                        current.id(),
                                        senderName,
                                        senderPhone,
                                        recipientName,
                                        recipientPhone,
                                        recipientAddress,
                                        itemDescription,
                                        now);
                                ShipmentRow row =
                                        shipments
                                                .findByNo(appNo, false)
                                                .orElseThrow(
                                                        () -> unavailable("寄件申请保存后读取失败"));
                                return toDetail(row, Role.student);
                            });
            if (created != null) {
                return new SubmitResult(created, true);
            }
            var replayed = readExisting(student.id(), token);
            if (replayed != null) {
                return new SubmitResult(replayed, false);
            }
            throw unavailable("寄件申请保存异常，请重试");
        } catch (DuplicateKeyException duplicate) {
            String message = duplicate.getMostSpecificCause().getMessage();
            if (message != null && message.contains("uq_shipment_applicant_token")) {
                var replayed = readExisting(student.id(), token);
                if (replayed != null) {
                    return new SubmitResult(replayed, false);
                }
            }
            throw conflict("寄件申请重复提交冲突，请刷新后核对");
        }
    }

    @Transactional(readOnly = true)
    public Page list(Principal principal, Filters filters) {
        Account actor = sessions.require(principal, false, false, Role.student, Role.staff, Role.admin);
        String ownerScope = actor.role() == Role.student ? actor.id() : null;
        Search search = search(ownerScope, filters == null ? new Filters(null, null, null, null, null, null) : filters);
        var result =
                shipments.search(
                        search.applicantAccountId(),
                        search.status(),
                        search.start(),
                        search.endExclusive(),
                        search.keyword(),
                        search.page(),
                        search.size());
        boolean maskContacts = actor.role() != Role.student;
        var items =
                result.rows().stream().map(row -> toSummary(row, maskContacts)).toList();
        return new Page(items, search.page(), search.size(), result.total());
    }

    @Transactional(readOnly = true)
    public Detail detail(Principal principal, String rawNo) {
        Account actor = sessions.require(principal, false, false, Role.student, Role.staff, Role.admin);
        String no = applicationNo(rawNo);
        ShipmentRow row =
                shipments.findByNo(no, false).orElseThrow(() -> missing("寄件申请不存在"));
        if (actor.role() == Role.student && !actor.id().equals(row.applicantAccountId())) {
            throw forbidden("无权查看他人的寄件申请");
        }
        return toDetail(row, actor.role());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Detail accept(Principal principal, String rawNo, Accept input) {
        Account staff = sessions.require(principal, false, false, Role.staff);
        String no = applicationNo(rawNo);
        if (input == null || !Boolean.TRUE.equals(input.verified())) {
            throw invalid("verified", "须先核对申请信息与实际包裹一致");
        }
        ShipmentRow row =
                shipments.findByNo(no, true).orElseThrow(() -> missing("寄件申请不存在"));
        if ("ACCEPTED".equals(row.shipmentStatus())) {
            if (staff.id().equals(row.acceptedByAccountId())) {
                return toDetail(row, Role.staff);
            }
            throw conflict("该申请已由其他工作人员受理，请刷新最新状态");
        }
        if (!"PENDING_ACCEPTANCE".equals(row.shipmentStatus())) {
            throw conflict("当前状态为「" + statusLabel(row.shipmentStatus()) + "」，不可办理受理");
        }
        LocalDateTime now = atLeast(nowShanghai(), row.submittedAt().toLocalDateTime());
        if (shipments.accept(row.applicationId(), staff.id(), now) != 1) {
            throw conflict("寄件状态已变化，请刷新最新详情");
        }
        return reloadDetail(no, Role.staff);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Detail dispatch(Principal principal, String rawNo, Dispatch input) {
        Account staff = sessions.require(principal, false, false, Role.staff);
        String no = applicationNo(rawNo);
        if (input == null) throw invalid("body", "请填写寄出登记信息");
        String companyId = Inputs.id(input.companyId(), "companyId");
        String normalizedTracking = trackingNo(input.trackingNo());
        if (!Boolean.TRUE.equals(input.verified())) {
            throw invalid("verified", "请确认包裹已实际寄出");
        }

        ShipmentRow row =
                shipments.findByNo(no, true).orElseThrow(() -> missing("寄件申请不存在"));
        if ("DISPATCHED".equals(row.shipmentStatus())) {
            if (companyId.equals(row.companyId()) && normalizedTracking.equals(row.trackingNo())) {
                return toDetail(row, Role.staff);
            }
            throw conflict("该申请已登记寄出，不可重复改写寄出信息");
        }
        if (!"ACCEPTED".equals(row.shipmentStatus())) {
            throw conflict("当前状态为「" + statusLabel(row.shipmentStatus()) + "」，不可登记寄出");
        }
        if (references.company(companyId, false).isEmpty()) {
            throw conflict("companyId", "所选快递公司已不存在，请刷新后重新选择");
        }
        LocalDateTime now = atLeast(nowShanghai(), row.acceptedAt().toLocalDateTime());
        try {
            if (shipments.dispatch(row.applicationId(), companyId, normalizedTracking, staff.id(), now)
                    != 1) {
                throw conflict("寄件状态已变化，请刷新最新详情");
            }
        } catch (DuplicateKeyException duplicate) {
            String cause = duplicate.getMostSpecificCause().getMessage();
            if (cause != null && cause.contains("uq_shipment_company_tracking")) {
                throw conflict("trackingNo", "该快递公司下此运单号已被其他已寄出申请登记");
            }
            throw conflict("寄出登记冲突，请刷新后核对");
        } catch (DataIntegrityViolationException fkError) {
            if (fkError.getMostSpecificCause() instanceof SQLException sql
                    && sql.getErrorCode() == 1452) {
                throw conflict("companyId", "所选快递公司已不存在，请刷新后重新选择");
            }
            throw fkError;
        }
        return reloadDetail(no, Role.staff);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Detail cancel(Principal principal, String rawNo, Cancel input) {
        Account actor = sessions.require(principal, false, false, Role.student, Role.staff);
        String no = applicationNo(rawNo);
        if (actor.role() == Role.student) {
            ShipmentRow row =
                    shipments.findByNo(no, true).orElseThrow(() -> missing("寄件申请不存在"));
            if (!actor.id().equals(row.applicantAccountId())) {
                throw forbidden("无权取消他人的寄件申请");
            }
            if ("CANCELLED".equals(row.shipmentStatus())
                    && "STUDENT_CANCEL".equals(row.cancelMethod())
                    && actor.id().equals(row.cancelledByAccountId())) {
                return toDetail(row, Role.student);
            }
            if ("ACCEPTED".equals(row.shipmentStatus())) {
                throw conflict("申请已受理，无法自主取消，请联系驿站工作人员办理");
            }
            if (!"PENDING_ACCEPTANCE".equals(row.shipmentStatus())) {
                throw conflict("当前状态为「" + statusLabel(row.shipmentStatus()) + "」，无法自主取消");
            }
            LocalDateTime now = atLeast(nowShanghai(), row.submittedAt().toLocalDateTime());
            if (shipments.cancelByStudent(row.applicationId(), actor.id(), now) != 1) {
                throw conflict("寄件状态已变化，请刷新最新详情");
            }
            return reloadDetail(no, Role.student);
        }

        // Staff cancellation requires a valid non-blank cancel reason.
        String reason =
                requiredText(
                        input == null ? null : input.cancelReason(), "cancelReason", 200);
        ShipmentRow row =
                shipments.findByNo(no, true).orElseThrow(() -> missing("寄件申请不存在"));
        if ("CANCELLED".equals(row.shipmentStatus())
                && "STAFF_CANCEL".equals(row.cancelMethod())
                && actor.id().equals(row.cancelledByAccountId())) {
            return toDetail(row, Role.staff);
        }
        if ("DISPATCHED".equals(row.shipmentStatus())) {
            throw conflict("已寄出申请不支持普通取消，如需说明请使用记录更正");
        }
        if (!"ACCEPTED".equals(row.shipmentStatus())) {
            throw conflict("当前状态为「" + statusLabel(row.shipmentStatus()) + "」，不可办理工作人员取消");
        }
        LocalDateTime now = atLeast(nowShanghai(), row.acceptedAt().toLocalDateTime());
        if (shipments.cancelByStaff(row.applicationId(), actor.id(), now, reason) != 1) {
            throw conflict("寄件状态已变化，请刷新最新详情");
        }
        return reloadDetail(no, Role.staff);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Detail correct(Principal principal, String rawNo, Correction input) {
        Account staff = sessions.require(principal, false, false, Role.staff);
        String no = applicationNo(rawNo);
        if (input == null) throw invalid("body", "请填写更正内容");
        String type = input.correctionType();
        if (type == null || !CORRECTION_TYPES.contains(type)) {
            throw invalid("correctionType", "请选择有效的更正类型");
        }
        String reason = requiredText(input.correctionReason(), "correctionReason", 200);
        String note = optionalText(input.correctionNote(), "correctionNote", 500);

        ShipmentRow row =
                shipments.findByNo(no, true).orElseThrow(() -> missing("寄件申请不存在"));
        String status = row.shipmentStatus();
        boolean completed = "DISPATCHED".equals(status) || "CANCELLED".equals(status);
        LocalDateTime now = nowShanghai();

        if (completed) {
            if (!"APPEND_NOTE".equals(type)) {
                throw conflict("记录已完成，只能追加更正说明");
            }
            if (note == null) {
                throw invalid("correctionNote", "已完成记录追加说明时，更正说明必填且须含非空白字符");
            }
            shipments.insertCorrection(
                    row.applicationId(), "APPEND_NOTE", status, reason, note, staff.id(), now);
            return reloadDetail(no, Role.staff);
        }

        if (!"FIELD_EDIT".equals(type)) {
            throw conflict("当前申请尚未办结，请使用字段更正");
        }

        String nextSenderName =
                input.senderName() == null
                        ? row.senderName()
                        : Inputs.name(input.senderName(), "senderName");
        String nextSenderPhone =
                input.senderPhone() == null
                        ? row.senderPhone()
                        : Inputs.phone(input.senderPhone(), "senderPhone");
        String nextRecipientName =
                input.recipientName() == null
                        ? row.recipientName()
                        : Inputs.name(input.recipientName(), "recipientName");
        String nextRecipientPhone =
                input.recipientPhone() == null
                        ? row.recipientPhone()
                        : Inputs.phone(input.recipientPhone(), "recipientPhone");
        String nextRecipientAddress =
                input.recipientAddress() == null
                        ? row.recipientAddress()
                        : requiredText(input.recipientAddress(), "recipientAddress", 200);
        String nextItemDescription =
                input.itemDescription() == null
                        ? row.itemDescription()
                        : requiredText(input.itemDescription(), "itemDescription", 200);

        var diffs = new ArrayList<CorrectionItem>();
        collectDiff(diffs, "sender_name", row.senderName(), nextSenderName);
        collectDiff(diffs, "sender_phone", row.senderPhone(), nextSenderPhone);
        collectDiff(diffs, "recipient_name", row.recipientName(), nextRecipientName);
        collectDiff(diffs, "recipient_phone", row.recipientPhone(), nextRecipientPhone);
        collectDiff(diffs, "recipient_address", row.recipientAddress(), nextRecipientAddress);
        collectDiff(diffs, "item_description", row.itemDescription(), nextItemDescription);

        if (diffs.isEmpty()) {
            throw invalid("correctionType", "未检测到任何字段变化，请修改至少一项信息");
        }

        int updated =
                shipments.updateEditableFields(
                        row.applicationId(),
                        nextSenderName,
                        nextSenderPhone,
                        nextRecipientName,
                        nextRecipientPhone,
                        nextRecipientAddress,
                        nextItemDescription);
        if (updated != 1) {
            throw conflict("记录状态已变化，请刷新最新详情");
        }
        String correctionId =
                shipments.insertCorrection(
                        row.applicationId(), "FIELD_EDIT", status, reason, note, staff.id(), now);
        shipments.insertCorrectionItems(correctionId, diffs);
        return reloadDetail(no, Role.staff);
    }

    private Detail readExisting(String applicantId, String submitToken) {
        return readTx.execute(
                status ->
                        shipments
                                .findByApplicantAndToken(applicantId, submitToken)
                                .map(row -> toDetail(row, Role.student))
                                .orElse(null));
    }

    private Detail reloadDetail(String applicationNo, Role role) {
        ShipmentRow updated =
                shipments
                        .findByNo(applicationNo, false)
                        .orElseThrow(() -> unavailable("寄件记录刷新失败"));
        return toDetail(updated, role);
    }

    private Summary toSummary(ShipmentRow row, boolean maskContacts) {
        return new Summary(
                row.applicationNo(),
                row.applicantAccountNo(),
                row.shipmentStatus(),
                maskContacts ? maskName(row.senderName()) : row.senderName(),
                maskContacts ? maskPhone(row.senderPhone()) : row.senderPhone(),
                maskContacts ? maskName(row.recipientName()) : row.recipientName(),
                maskContacts ? maskPhone(row.recipientPhone()) : row.recipientPhone(),
                row.itemDescription(),
                row.submittedAt(),
                row.companyId(),
                row.companyName(),
                row.trackingNo(),
                row.dispatchedAt(),
                row.cancelMethod(),
                row.cancelledAt());
    }

    private Detail toDetail(ShipmentRow row, Role role) {
        boolean mask = role == Role.admin;
        boolean includeAddress = role != Role.admin;
        boolean includeSensitiveDiffs = role == Role.staff;
        var correctionRows = shipments.corrections(row.applicationId());
        Map<String, List<CorrectionItem>> itemMap =
                includeSensitiveDiffs
                        ? shipments.correctionItemsByApplication(row.applicationId())
                        : Map.of();
        var corrections =
                correctionRows.stream()
                        .map(
                                c ->
                                        new CorrectionRecord(
                                                c.correctionId(),
                                                c.correctionType(),
                                                c.statusAtCorrection(),
                                                c.correctionReason(),
                                                c.correctionNote(),
                                                c.correctedByAccountNo(),
                                                c.correctedAt(),
                                                includeSensitiveDiffs
                                                        ? itemMap.getOrDefault(
                                                                c.correctionId(), List.of())
                                                        : null))
                        .toList();
        return new Detail(
                row.applicationNo(),
                row.applicantAccountNo(),
                row.shipmentStatus(),
                mask ? maskName(row.senderName()) : row.senderName(),
                mask ? maskPhone(row.senderPhone()) : row.senderPhone(),
                mask ? maskName(row.recipientName()) : row.recipientName(),
                mask ? maskPhone(row.recipientPhone()) : row.recipientPhone(),
                includeAddress ? row.recipientAddress() : null,
                row.itemDescription(),
                row.submittedAt(),
                row.acceptedByAccountNo(),
                row.acceptedAt(),
                row.companyId(),
                row.companyName(),
                row.trackingNo(),
                row.dispatchedByAccountNo(),
                row.dispatchedAt(),
                row.cancelMethod(),
                row.cancelledByAccountNo(),
                row.cancelledAt(),
                row.cancelReason(),
                corrections);
    }

    private static void collectDiff(
            List<CorrectionItem> diffs, String fieldCode, String oldValue, String newValue) {
        if (!Arrays.equals(
                oldValue.getBytes(StandardCharsets.UTF_8),
                newValue.getBytes(StandardCharsets.UTF_8))) {
            diffs.add(new CorrectionItem(fieldCode, oldValue, newValue));
        }
    }

    private LocalDateTime nowShanghai() {
        return clock.instant().atOffset(SHANGHAI).withNano(0).toLocalDateTime();
    }

    private static LocalDateTime atLeast(LocalDateTime now, LocalDateTime floor) {
        return floor != null && now.isBefore(floor) ? floor : now;
    }
}
