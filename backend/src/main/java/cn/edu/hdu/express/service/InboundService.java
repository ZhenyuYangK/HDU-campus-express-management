package cn.edu.hdu.express.service;

import static cn.edu.hdu.express.common.exception.ApiException.*;
import static cn.edu.hdu.express.service.InboundRules.*;

import cn.edu.hdu.express.common.validation.Inputs;
import cn.edu.hdu.express.dto.request.InboundRequests.*;
import cn.edu.hdu.express.dto.response.InboundResponses.*;
import cn.edu.hdu.express.entity.Role;
import cn.edu.hdu.express.repository.InboundRepository;
import cn.edu.hdu.express.repository.InboundRepository.Parcel;
import cn.edu.hdu.express.repository.ReferenceRepository;
import cn.edu.hdu.express.service.SessionAccess.Principal;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
public class InboundService {
    private final InboundRepository records;
    private final ReferenceService references;
    private final ReferenceRepository companies;
    private final SessionAccess sessions;
    private final InboundTransactions tx;
    private final PickupCodeGenerator codes;
    private final ObjectProvider<StudentParcelPort> students;

    public InboundService(
            InboundRepository records,
            ReferenceService references,
            ReferenceRepository companies,
            SessionAccess sessions,
            InboundTransactions tx,
            PickupCodeGenerator codes,
            ObjectProvider<StudentParcelPort> students) {
        this.records = records;
        this.references = references;
        this.companies = companies;
        this.sessions = sessions;
        this.tx = tx;
        this.codes = codes;
        this.students = students;
    }

    private StudentParcelPort studentPort() {
        var port = students.getIfAvailable();
        if (port == null) throw unavailable("学生拒收服务暂不可用，请稍后重试");
        return port;
    }

    private void company(String id, boolean lock) {
        companies
                .company(Inputs.id(id, "companyId"), lock)
                .orElseThrow(() -> missing("快递公司不存在，请重新选择"));
    }

    private String location(String value) {
        if (value == null || !references.locations().contains(value))
            throw invalid("locationCode", "请选择有效存放位置");
        return value;
    }

    private static void version(Parcel p, Long expected) {
        if (expected == null || expected < 0) throw invalid("version", "请提供有效记录版本");
        if (expected != p.row().version()) throw conflict("记录已变化，请重新核对。");
    }

    private static void requireStatus(Parcel p, String status) {
        if (!status.equals(p.row().packageStatus())) throw conflict("当前包裹状态不允许该操作");
    }

    private Result result(
            String no,
            InboundTransactions.Actor actor,
            boolean created,
            boolean changed,
            boolean label) {
        Parcel parcel = records.find(no, false);
        Row row = parcel.row();
        return new Result(
                new Receipt(
                        no,
                        row.packageStatus(),
                        row.version(),
                        row.returnInfo() == null ? null : row.returnInfo().returnNo(),
                        label ? parcel.pickup() : null,
                        label ? row.locationCode() : null,
                        row.linkStatus(),
                        changed,
                        actor.time()),
                created);
    }

    private static Row publicRow(Parcel p) {
        if (p == null) return null;
        Row r = p.row();
        ReturnInfo info = r.returnInfo();
        if (info != null)
            info =
                    new ReturnInfo(
                            info.returnNo(),
                            info.returnSource(),
                            info.returnReason(),
                            null,
                            info.returnDestination(),
                            info.refusalRequestNo(),
                            info.startedAt(),
                            info.startedBy(),
                            info.completedAt(),
                            info.completedBy());
        return new Row(
                r.inboundNo(),
                r.companyId(),
                r.companyName(),
                r.trackingNo(),
                mask(r.receiverName()),
                maskedPhone(r.receiverPhone()),
                r.locationCode(),
                r.packageStatus(),
                r.linkStatus(),
                r.arrivedAt(),
                r.version(),
                info);
    }

    private static String maskedPhone(String phone) {
        return phone.substring(0, 3) + "****" + phone.substring(7);
    }

    @Transactional(readOnly = true)
    public Options options(Principal actor) {
        sessions.require(actor, false, false, Role.staff);
        return new Options(references.companies(), references.locations());
    }

    @Transactional(readOnly = true)
    public Check check(Principal actor, String id, String raw) {
        sessions.require(actor, false, false, Role.staff);
        company(id, false);
        String number = tracking(raw);
        return new Check(
                publicRow(records.byTracking(id, number, true)),
                publicRow(records.byTracking(id, number, false)));
    }

    @Transactional(readOnly = true)
    public Page list(Principal actor, Filters filters) {
        sessions.require(actor, false, false, Role.admin, Role.staff);
        var search = search(filters);
        var page = records.search(search);
        return new Page(
                page.records().stream().map(InboundService::publicRow).toList(),
                search.page(),
                search.size(),
                page.count());
    }

    @Transactional(readOnly = true)
    public Detail detail(Principal actor, String no) {
        boolean staff =
                sessions.require(actor, false, false, Role.admin, Role.staff).role() == Role.staff;
        String inboundNo = no.startsWith("TJ") ? records.inboundForReturn(no) : no;
        Parcel p = records.find(inboundNo, false);
        var port = students.getIfAvailable();
        var history = port == null ? null : Objects.requireNonNull(port.history(p.id()));
        List<Refusal> refusals =
                history == null
                        ? null
                        : history.refusals().stream()
                                .map(
                                        r ->
                                                staff
                                                        ? r
                                                        : new Refusal(
                                                                r.requestNo(),
                                                                r.status(),
                                                                r.requestedAt(),
                                                                r.withdrawnAt(),
                                                                null))
                                .toList();
        return new Detail(
                staff ? p.row() : publicRow(p),
                p.operator(),
                staff ? p.pickup() : null,
                p.previousNo(),
                staff ? p.studentNo() : null,
                p.method(),
                p.linked(),
                p.linkedBy(),
                staff ? records.linkHistory(inboundNo) : null,
                records.history(p, staff),
                refusals,
                history == null ? null : history.pickedUpAt(),
                history != null);
    }

    public Result register(Principal principal, Register input) {
        return tx.run(
                principal,
                "register",
                input.submissionId(),
                input,
                actor -> {
                    String number = tracking(input.trackingNo());
                    String name = Inputs.name(input.receiverName(), "receiverName");
                    String phone = Inputs.phone(input.receiverPhone(), "receiverPhone");
                    String loc = location(input.locationCode());
                    company(input.companyId(), true);
                    if (records.byTracking(input.companyId(), number, true) != null)
                        throw conflict("trackingNo", "同公司同号有未办结记录，请先核对");
                    Parcel old = null;
                    if (input.previousInboundNo() != null) {
                        if (!Boolean.TRUE.equals(input.sameParcel()))
                            throw invalid("sameParcel", "请核实同一包裹再次到站");
                        old = records.find(input.previousInboundNo(), true);
                        if (!Set.of("PICKED_UP", "RETURNED").contains(old.row().packageStatus())
                                || !input.companyId().equals(old.row().companyId())
                                || !number.equals(old.row().trackingNo()))
                            throw conflict("previousInboundNo", "上次记录不符合重新入库条件，请重新查重");
                        if (records.hasSuccessor(old.id()))
                            throw conflict("previousInboundNo", "该记录已有后续入库，请重新查重并核对上次入库编号");
                    } else if (input.sameParcel() != null)
                        throw invalid("previousInboundNo", "请指定上次记录");
                    var student = records.student(phone, true, true);
                    String code = codes.next(old == null ? null : old.pickup());
                    String no = records.number("RK", actor.local().toLocalDate());
                    String id =
                            records.insert(
                                    no,
                                    input.companyId(),
                                    number,
                                    name,
                                    phone,
                                    loc,
                                    code,
                                    actor.local(),
                                    actor.id(),
                                    old == null ? null : old.id());
                    if (student != null)
                        records.assign(id, student.id(), "自动匹配", actor.local(), null);
                    return result(no, actor, true, true, true);
                });
    }

    public Result confirm(Principal principal, String no, Duplicate input) {
        return tx.run(
                principal,
                "duplicate",
                input.submissionId(),
                List.of(no, input),
                actor -> {
                    if (input.isDuplicate() == null) throw invalid("isDuplicate", "请选择核对结论");
                    Parcel p = records.find(no, true);
                    if (!p.row().companyId().equals(Inputs.id(input.companyId(), "companyId"))
                            || !p.row().trackingNo().equals(tracking(input.trackingNo()))
                            || Set.of("PICKED_UP", "RETURNED").contains(p.row().packageStatus()))
                        throw conflict("原查重记录已变化，请重新查重");
                    records.confirm(p.id(), input.isDuplicate(), actor.id(), actor.local());
                    return result(no, actor, true, true, false);
                });
    }

    @Transactional(readOnly = true)
    public CandidateResult preview(Principal actor, String no, Candidate input) {
        sessions.require(actor, false, false, Role.staff);
        var p = records.find(no, false);
        if ((input.studentNo() == null) == (input.receiverPhone() == null))
            throw invalid("studentNo", "请提交学号或新手机号之一");
        InboundRepository.Student student;
        if (input.studentNo() != null) {
            requireStatus(p, "PENDING_PICKUP");
            if (p.account() != null) throw conflict("该包裹已有归属");
            student =
                    records.student(
                            Inputs.accountNumber(input.studentNo(), Role.student), false, false);
            if (student == null) throw missing("未找到学生");
            if (!p.row().receiverPhone().equals(student.phone())) throw conflict("学生绑定号码与收件手机号不一致");
        } else {
            if (!Set.of("PENDING_PICKUP", "REFUSED_PENDING_RETURN")
                    .contains(p.row().packageStatus())) throw conflict("当前状态禁止更正手机号");
            String phone = Inputs.phone(input.receiverPhone(), "receiverPhone");
            // 原号保存不会重算归属，预览也不能把换绑后的新持有人当作包裹归属人。
            if (phone.equals(p.row().receiverPhone())) {
                student = p.studentNo() == null ? null : records.student(p.studentNo(), false, false);
            } else {
                student = records.student(phone, true, false);
            }
            if (student == null && "REFUSED_PENDING_RETURN".equals(p.row().packageStatus()))
                throw conflict("拒收待退件时新号码必须匹配学生");
        }
        return new CandidateResult(
                student != null,
                student == null ? null : student.id(),
                student == null ? null : mask(student.name()),
                input.studentNo() != null ? maskedPhone(student.phone()) : null,
                p.row().version());
    }

    public Result link(Principal principal, String no, Link input) {
        return tx.run(
                principal,
                "link",
                input.submissionId(),
                List.of(no, input),
                actor -> {
                    if (!Boolean.TRUE.equals(input.confirmed()))
                        throw invalid("confirmed", "请先确认账号信息");
                    var p = records.find(no, true);
                    version(p, input.version());
                    requireStatus(p, "PENDING_PICKUP");
                    if (p.account() != null) throw conflict("已有关联记录");
                    var student =
                            records.student(
                                    Inputs.accountNumber(input.studentNo(), Role.student),
                                    false,
                                    true);
                    if (student == null) throw missing("未找到学生");
                    if (!student.phone().equals(p.row().receiverPhone()))
                        throw conflict("手机号不一致，不能补关联");
                    records.assign(p.id(), student.id(), "人工补关联", actor.local(), actor.id());
                    records.advance(p, "PENDING_PICKUP");
                    return result(no, actor, false, true, false);
                });
    }

    public Result start(Principal principal, String no, String request, Start input) {
        boolean manual = request == null;
        return tx.run(
                principal,
                manual ? "manual" : "refusal",
                input.submissionId(),
                Arrays.asList(no, request, input),
                actor -> {
                    if (!manual
                            && (request.isBlank()
                                    || request.length() > 32
                                    || !request.matches("[!-~]+")))
                        throw invalid("requestNo", "请核对拒收申请编号");
                    String reason =
                            input.returnReason() == null && !manual ? "学生拒收" : input.returnReason();
                    String detail = text(input.reasonDetail(), "reasonDetail", 200, false);
                    reason(reason, detail, manual);
                    choice(input.returnDestination(), DESTINATIONS, "returnDestination");
                    var p = records.find(no, true);
                    version(p, input.version());
                    requireStatus(p, manual ? "PENDING_PICKUP" : "REFUSED_PENDING_RETURN");
                    if (p.row().returnInfo() != null || actor.time().isBefore(p.row().arrivedAt()))
                        throw conflict("请核对退件记录和到站时间");
                    if (!manual && p.account() == null) throw conflict("拒收包裹缺少归属");
                    String returnNo = records.number("TJ", actor.local().toLocalDate());
                    records.start(
                            p.id(),
                            returnNo,
                            request,
                            reason,
                            detail,
                            input.returnDestination(),
                            actor.local(),
                            actor.id());
                    records.advance(p, "RETURNING");
                    if (!manual)
                        studentPort().startReturn(p.id(), p.account(), request, actor.time());
                    return result(no, actor, true, true, false);
                });
    }

    public Result finish(Principal principal, String returnNo, Complete input) {
        return tx.run(
                principal,
                "finish",
                input.submissionId(),
                List.of(returnNo, input),
                actor -> {
                    if (!Boolean.TRUE.equals(input.handedOver()))
                        throw invalid("handedOver", "请先确认实际交接");
                    String no = records.inboundForReturn(returnNo);
                    Parcel p = records.find(no, true);
                    version(p, input.version());
                    requireStatus(p, "RETURNING");
                    ReturnInfo ret = p.row().returnInfo();
                    if (actor.time().isBefore(ret.startedAt())) throw conflict("完成时间早于开始时间");
                    records.finish(p.returnId(), actor.local(), actor.id());
                    records.advance(p, "RETURNED");
                    if (ret.refusalRequestNo() != null)
                        studentPort()
                                .finishReturn(
                                        p.id(), p.account(), ret.refusalRequestNo(), actor.time());
                    return result(no, actor, false, true, false);
                });
    }

    private record Change(String before, String after) {}

    private Change fieldChange(Parcel p, boolean ret, Correction input) {
        String raw = input.value();
        String field = input.field();
        if (field == null || raw == null) throw invalid("field", "请选择更正字段并填写新值");
        if (!"receiverPhone".equals(field) && input.expectedAccountId() != null)
            throw invalid("expectedAccountId", "仅更正手机号时填写");
        if (ret) {
            var info = p.row().returnInfo();
            boolean manual = info.refusalRequestNo() == null;
            return switch (field) {
                case "returnReason" -> {
                    reason(raw, info.reasonDetail(), manual);
                    yield new Change(info.returnReason(), raw);
                }
                case "returnDestination" ->
                        new Change(info.returnDestination(), choice(raw, DESTINATIONS, field));
                case "reasonDetail" -> {
                    String detail = text(raw, field, 200, false);
                    reason(info.returnReason(), detail, manual);
                    yield new Change(info.reasonDetail(), detail);
                }
                default -> throw invalid("field", "退件记录不允许更正该字段");
            };
        }
        var r = p.row();
        return switch (field) {
            case "receiverName" -> new Change(r.receiverName(), Inputs.name(raw, field));
            case "trackingNo" -> new Change(r.trackingNo(), tracking(raw));
            case "receiverPhone" -> {
                if ("RETURNING".equals(r.packageStatus())) throw conflict("退件中禁止更正手机号");
                yield new Change(r.receiverPhone(), Inputs.phone(raw, field));
            }
            case "locationCode" -> new Change(r.locationCode(), location(raw));
            default -> throw invalid("field", "入库记录不允许更正该字段");
        };
    }

    public Result correct(Principal principal, String target, boolean ret, Correction input) {
        return tx.run(
                principal,
                ret ? "returnCorrection" : "inboundCorrection",
                input.submissionId(),
                List.of(target, input),
                actor -> {
                    String reason = text(input.reason(), "reason", 200, true);
                    String no = ret ? records.inboundForReturn(target) : target;
                    var p = records.find(no, true);
                    version(p, input.version());
                    String status = p.row().packageStatus();
                    if (Set.of("PICKED_UP", "RETURNED").contains(status)) {
                        if (input.field() != null
                                || input.value() != null
                                || input.expectedAccountId() != null) throw conflict("已办结，仅能追加说明");
                        String note = text(input.note(), "note", 500, true);
                        records.audit(
                                p,
                                ret,
                                null,
                                null,
                                null,
                                p.account(),
                                reason,
                                note,
                                actor.id(),
                                actor.local());
                    } else {
                        if (input.note() != null) throw invalid("note", "未完成记录仅支持字段更正");
                        Change change = fieldChange(p, ret, input);
                        if (Objects.equals(change.before, change.after))
                            return result(no, actor, false, false, false);
                        String owner = p.account();
                        if ("receiverPhone".equals(input.field())) {
                            var student = records.student(change.after, true, true);
                            owner = student == null ? null : student.id();
                            if (owner == null && "REFUSED_PENDING_RETURN".equals(status))
                                throw conflict("拒收待退件时新手机号必须匹配学生");
                            if (input.expectedAccountId() == null)
                                throw invalid("expectedAccountId", "请先预览归属");
                            if (!Objects.equals(
                                    owner == null ? "NONE" : owner, input.expectedAccountId()))
                                throw conflict("候选归属已变化，请重新核对");
                        }
                        records.edit(p, input.field(), change.after);
                        String correction =
                                records.audit(
                                        p,
                                        ret,
                                        input.field(),
                                        change.before,
                                        change.after,
                                        owner,
                                        reason,
                                        null,
                                        actor.id(),
                                        actor.local());
                        if (!Objects.equals(owner, p.account())) {
                            records.assign(p.id(), owner, "手机号更正", actor.local(), actor.id());
                            if ("REFUSED_PENDING_RETURN".equals(status)) {
                                String ended =
                                        studentPort()
                                                .endByCorrection(
                                                        p.id(),
                                                        p.account(),
                                                        correction,
                                                        actor.id(),
                                                        actor.time());
                                records.ended(correction, ended);
                                status = "PENDING_PICKUP";
                            }
                        }
                    }
                    records.advance(p, status);
                    return result(no, actor, true, true, false);
                });
    }
}
