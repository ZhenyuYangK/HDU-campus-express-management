package cn.edu.hdu.express.service;

import cn.edu.hdu.express.common.exception.ApiException;
import cn.edu.hdu.express.dto.request.StudentRequests.*;
import cn.edu.hdu.express.dto.response.StudentParcel;
import cn.edu.hdu.express.entity.Role;
import cn.edu.hdu.express.repository.StudentRepository;
import cn.edu.hdu.express.service.ParcelOperations.Action;
import cn.edu.hdu.express.service.SessionAccess.Principal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.*;
import java.util.Locale;
import static cn.edu.hdu.express.common.exception.ApiException.*;

@Service
public class StudentService {
    private final SessionAccess sessions;
    private final ParcelOperations parcels;
    private final StudentRepository records;
    private final Clock clock;
    private final TransactionTemplate tx;

    public StudentService(SessionAccess sessions, ParcelOperations parcels,
                          StudentRepository records, Clock clock, PlatformTransactionManager manager) {
        this.sessions = sessions;
        this.parcels = parcels;
        this.records = records;
        this.clock = clock;
        tx = new TransactionTemplate(manager);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    @Transactional(readOnly = true)
    public StudentParcel.Page list(Principal actor, String status, int page, int size) {
        String id = sessions.require(actor, false, false, Role.student).id();
        if (status != null) InboundRules.choice(status, InboundRules.STATUSES, "status");
        if (page < 1 || size < 1 || size > 100) throw invalid("page", "请检查分页参数");
        return new StudentParcel.Page(records.list(id, status, size, (long) (page - 1) * size),
                page, size, records.count(id, status));
    }

    @Transactional(readOnly = true)
    public StudentParcel detail(Principal actor, String no) {
        return records.detail(sessions.require(actor, false, false, Role.student).id(), no);
    }

    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.ofHours(8)).withNano(0);
    }

    private String lock(Principal actor, Long version) {
        if (version == null || version < 0) throw invalid("version", "请刷新包裹详情");
        return sessions.require(actor, true, false, Role.student).id();
    }

    private record Verification(StudentParcel parcel, ApiException failure) {}

    public StudentParcel direct(Principal actor, DirectPickup input) {
        String key = input.submissionId();
        if (key == null || !key.matches("(?i)[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}"))
            throw invalid("submissionId", "请提供有效提交标识");
        return verify(actor, null, new Pickup(null, input.pickupCode(), input.phoneSuffix()),
                key.toLowerCase(Locale.ROOT));
    }

    public StudentParcel pickup(Principal actor, String no, Pickup input) {
        return verify(actor, no, input, null);
    }

    private Verification failed(String id, StudentRepository.Attempt attempt, ApiException error) {
        int count = attempt.until() == null ? attempt.failures() + 1 : 1;
        records.failed(id, count, count == 5 ? now().plusMinutes(10) : null);
        return new Verification(null, count == 5 ? conflict("连续5次核验失败，自助取件暂停10分钟") : error);
    }

    private StudentParcel verify(Principal actor, String selected, Pickup input, String submission) {
        if (input.pickupCode() == null || !input.pickupCode().matches("[A-Za-z0-9]{6}"))
            throw invalid("pickupCode", "请输入6位英文字母或数字");
        if (input.phoneSuffix() == null || !input.phoneSuffix().matches("[0-9]{4}"))
            throw invalid("phoneSuffix", "请输入收件手机号后四位");

        // 错误次数必须先提交再向HTTP层报告失败。状态或事件写入异常仍回滚整个事务。
        Verification result = tx.execute(transaction -> {
            boolean direct = submission != null;
            String id = direct ? sessions.require(actor, true, false, Role.student).id()
                    : lock(actor, input.version());
            if (direct) {
                String original = records.submitted(id, submission);
                if (original != null) return new Verification(records.detail(id, original), null);
            }
            var selectedParcel = direct ? null : parcels.lockOwned(selected, id);
            if (!direct && records.pickedBefore(selectedParcel.inboundId(), id, input.version()))
                return new Verification(records.detail(id, selected), null);
            var attempt = records.attempt(id);
            if (attempt.until() != null && now().isBefore(attempt.until()))
                throw conflict("自助取件已暂停，请稍后重试");
            String code = input.pickupCode().toUpperCase(Locale.ROOT);
            String no = direct ? records.openInbound(code) : selected;
            if (no == null) return failed(id, attempt, invalid("pickupCode", "取件码无效，请核对后重试"));
            var p = direct ? parcels.lockOwned(no, id) : selectedParcel;
            if (!direct && p.version() != input.version()) throw conflict("包裹已变化，请刷新详情");
            if (!"PENDING_PICKUP".equals(p.status()))
                throw conflict(switch (p.status()) {
                    case "REFUSED_PENDING_RETURN" -> "已申请拒收，取件已暂停";
                    case "RETURNING", "RETURNED" -> "包裹已进入退件流程，无法取件";
                    default -> "包裹已取件，无法重复出库";
                });
            if (!p.pickupCode().equals(code))
                return failed(id, attempt, invalid("pickupCode", "取件码不符，请核对后重试"));
            if (!p.phoneSuffix().equals(input.phoneSuffix()))
                return failed(id, attempt, invalid("phoneSuffix", "收件手机号后四位不符，请核对后重试"));
            parcels.apply(no, id, p.version(), Action.PICK_UP);
            records.picked(p.inboundId(), id, p.version(), now(), submission);
            return new Verification(records.detail(id, no), null);
        });
        if (result.failure() != null) throw result.failure();
        return result.parcel();
    }

    public StudentParcel refuse(Principal actor, String no, Refuse input) {
        String reason = InboundRules.text(input.reason(), "reason", 100, false);
        return tx.execute(transaction -> {
            String id = lock(actor, input.version());
            var p = parcels.lockOwned(no, id);
            if ("REFUSED_PENDING_RETURN".equals(p.status())
                    || records.refusedBefore(p.inboundId(), id, input.version()))
                return records.detail(id, no);
            parcels.apply(no, id, input.version(), Action.REFUSE);
            records.refuse(p.inboundId(), id, p.version(), reason, now());
            return records.detail(id, no);
        });
    }

    public StudentParcel withdraw(Principal actor, String no, String request, Withdraw input) {
        return tx.execute(transaction -> {
            String id = lock(actor, input.version());
            var p = parcels.lockOwned(no, id);
            if (!records.withdrawnBefore(p.inboundId(), id, request, input.version())) {
                parcels.apply(no, id, input.version(), Action.WITHDRAW);
                records.withdraw(p.inboundId(), id, request, p.version(), now());
            }
            return records.detail(id, no);
        });
    }
}
