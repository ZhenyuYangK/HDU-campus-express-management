package cn.edu.hdu.express.service;

import cn.edu.hdu.express.common.exception.ApiException;
import cn.edu.hdu.express.common.validation.Inputs;
import cn.edu.hdu.express.dto.request.StatisticRequests.*;
import cn.edu.hdu.express.dto.response.StatisticResponses.*;
import cn.edu.hdu.express.entity.Role;
import cn.edu.hdu.express.repository.StatisticRepository;
import cn.edu.hdu.express.repository.StatisticRepository.IndicatorRow;
import cn.edu.hdu.express.service.SessionAccess.Principal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** LOG-005-01～08：统计查看权限、期间校验、七项指标计算与核对编排，不持久保存查询条件与结果。 */
@Service
public class StatisticService {
    private static final Logger LOG = LoggerFactory.getLogger(StatisticService.class);
    private static final ZoneOffset SHANGHAI = ZoneOffset.ofHours(8);

    private static final String INBOUND = "REQ-002";
    private static final String STUDENT = "REQ-003";
    private static final String SHIPMENT = "REQ-004";

    private static final Map<String, String> EXPECTED =
            Map.of(
                    "PERIOD_INBOUND", "PERIOD",
                    "PERIOD_PICKUP", "PERIOD",
                    "CURRENT_PENDING_PICKUP", "POINT",
                    "PERIOD_DISPATCH", "PERIOD",
                    "PERIOD_EFFECTIVE_REFUSAL", "PERIOD",
                    "PERIOD_RETURN_COMPLETED", "PERIOD",
                    "PERIOD_SHIPMENT_CANCEL", "PERIOD");

    private final StatisticRepository statistics;
    private final InboundStatistics inbound;
    private final StudentStatistics student;
    private final ShipmentStatistics shipments;
    private final SessionAccess sessions;
    private final Clock clock;

    public StatisticService(
            StatisticRepository statistics,
            InboundStatistics inbound,
            StudentStatistics student,
            ShipmentStatistics shipments,
            SessionAccess sessions,
            Clock clock) {
        this.statistics = statistics;
        this.inbound = inbound;
        this.student = student;
        this.shipments = shipments;
        this.sessions = sessions;
        this.clock = clock;
    }

    public Summary summary(Principal principal, Filters filters) {
        requireViewer(principal);
        Period period = period(filters == null ? null : filters.from(), filters == null ? null : filters.to());
        OffsetDateTime queriedAt = now();
        Computed computed = compute(period);
        if (computed.failureSources().size() >= 3) {
            throw ApiException.unavailable("统计来源暂不可用，请稍后重试");
        }
        List<Result> results = new ArrayList<>();
        for (IndicatorRow row : dictionary()) {
            Long value = computed.values().get(row.code());
            results.add(
                    new Result(
                            toIndicator(row),
                            value,
                            value != null,
                            value == null ? computed.failedSource(row.code()) : null));
        }
        return new Summary(
                period,
                queriedAt,
                now(),
                computed.failureSources().isEmpty(),
                List.copyOf(computed.failureSources().keySet()),
                List.copyOf(results));
    }

    public Detail detail(Principal principal, DetailFilters filters) {
        requireViewer(principal);
        if (filters == null) throw ApiException.invalid("request", "请提交统计查询条件");
        IndicatorRow indicator = indicator(filters.indicator());
        Period period = period(filters.from(), filters.to());
        int page = page(filters.page());
        int size = size(filters.size());
        long offset = (long) (page - 1) * size;
        OffsetDateTime queriedAt = now();
        PageView view;
        try {
            view =
                    switch (indicator.code()) {
                        case "PERIOD_INBOUND" ->
                                PageView.from(
                                        inbound.inboundPage(
                                                period.from(), period.to().plusDays(1), size, offset),
                                        "INBOUND",
                                        InboundStatistics.InboundItem::inboundNo,
                                        InboundStatistics.InboundItem::trackingNo,
                                        InboundStatistics.InboundItem::arrivedAt,
                                        InboundStatistics.InboundItem::status,
                                        InboundStatistics.InboundItem::companyId,
                                        InboundStatistics.InboundItem::companyName);
                        case "PERIOD_PICKUP" ->
                                PageView.from(
                                        student.pickupPage(period.from(), period.to(), size, offset),
                                        "PICKUP_COMPLETED",
                                        StudentStatistics.PickupItem::inboundNo,
                                        StudentStatistics.PickupItem::trackingNo,
                                        StudentStatistics.PickupItem::pickedUpAt,
                                        StudentStatistics.PickupItem::status,
                                        StudentStatistics.PickupItem::companyId,
                                        StudentStatistics.PickupItem::companyName);
                        case "CURRENT_PENDING_PICKUP" ->
                                PageView.from(
                                        inbound.pendingPage(size, offset),
                                        "PENDING_PICKUP",
                                        InboundStatistics.InboundItem::inboundNo,
                                        InboundStatistics.InboundItem::trackingNo,
                                        InboundStatistics.InboundItem::arrivedAt,
                                        InboundStatistics.InboundItem::status,
                                        InboundStatistics.InboundItem::companyId,
                                        InboundStatistics.InboundItem::companyName);
                        case "PERIOD_DISPATCH" ->
                                PageView.from(
                                        shipments.dispatchedPage(
                                                period.from(), period.to(), size, offset),
                                        "DISPATCHED",
                                        ShipmentStatistics.DispatchedItem::applicationNo,
                                        ShipmentStatistics.DispatchedItem::trackingNo,
                                        ShipmentStatistics.DispatchedItem::dispatchedAt,
                                        ShipmentStatistics.DispatchedItem::shipmentStatus,
                                        ShipmentStatistics.DispatchedItem::companyId,
                                        ShipmentStatistics.DispatchedItem::companyName);
                        case "PERIOD_EFFECTIVE_REFUSAL" ->
                                PageView.from(
                                        student.refusalPage(period.from(), period.to(), size, offset),
                                        "REFUSAL_SUBMITTED",
                                        StudentStatistics.RefusalItem::requestNo,
                                        StudentStatistics.RefusalItem::trackingNo,
                                        StudentStatistics.RefusalItem::requestedAt,
                                        StudentStatistics.RefusalItem::status,
                                        StudentStatistics.RefusalItem::companyId,
                                        StudentStatistics.RefusalItem::companyName);
                        case "PERIOD_RETURN_COMPLETED" ->
                                PageView.from(
                                        inbound.returnPage(
                                                period.from(), period.to().plusDays(1), size, offset),
                                        "RETURN_COMPLETED",
                                        InboundStatistics.ReturnItem::returnNo,
                                        InboundStatistics.ReturnItem::trackingNo,
                                        InboundStatistics.ReturnItem::completedAt,
                                        InboundStatistics.ReturnItem::status,
                                        InboundStatistics.ReturnItem::companyId,
                                        InboundStatistics.ReturnItem::companyName);
                        case "PERIOD_SHIPMENT_CANCEL" ->
                                PageView.from(
                                        shipments.cancelledPage(
                                                period.from(), period.to(), size, offset),
                                        "CANCELLED",
                                        ShipmentStatistics.CancelledItem::applicationNo,
                                        null,
                                        ShipmentStatistics.CancelledItem::cancelledAt,
                                        ShipmentStatistics.CancelledItem::shipmentStatus,
                                        null,
                                        null);
                        default -> throw ApiException.invalid("indicator", "统计指标不存在");
                    };
        } catch (ApiException error) {
            throw error;
        } catch (RuntimeException error) {
            LOG.warn("statistic detail source failed indicator={} type={}", indicator.code(),
                    error.getClass().getSimpleName());
            throw ApiException.unavailable("统计来源暂时无法读取，请稍后重试");
        }
        return new Detail(
                toIndicator(indicator),
                period,
                queriedAt,
                now(),
                view.items(),
                page,
                size,
                view.total());
    }

    public Reconciliation check(Principal principal, ReconciliationInput input) {
        requireViewer(principal);
        if (input == null) throw ApiException.invalid("body", "请填写核对信息");
        IndicatorRow indicator = indicator(input.indicatorCode());
        Period period = period(input.from(), input.to());
        if (input.actualValue() == null) {
            throw ApiException.invalid("actualValue", "请输入核对的实际值");
        }
        if (input.actualValue() < 0) {
            throw ApiException.invalid("actualValue", "实际值不能为负数");
        }
        OffsetDateTime queriedAt = now();
        Computed computed = compute(period);
        Long systemValue = computed.values().get(indicator.code());
        return new Reconciliation(
                toIndicator(indicator),
                period,
                queriedAt,
                now(),
                computed.failureSources().isEmpty(),
                List.copyOf(computed.failureSources().keySet()),
                systemValue,
                input.actualValue(),
                systemValue == null ? null : input.actualValue() - systemValue);
    }

    private void requireViewer(Principal principal) {
        var account = sessions.require(principal, false, false, Role.staff, Role.admin);
        List<String> roles = statistics.viewRoles();
        if (roles.isEmpty()) {
            throw ApiException.unavailable("统计查看角色配置缺失，请联系管理员");
        }
        if (!roles.contains(account.role().name())) {
            throw ApiException.forbidden("当前角色无权查看统计");
        }
    }

    private List<IndicatorRow> dictionary() {
        List<IndicatorRow> rows = statistics.indicators();
        Set<String> actual = new LinkedHashSet<>();
        for (IndicatorRow row : rows) actual.add(row.code());
        if (!actual.equals(EXPECTED.keySet())) {
            throw ApiException.unavailable("统计指标配置不完整，请联系管理员");
        }
        for (IndicatorRow row : rows) {
            if (!EXPECTED.get(row.code()).equals(row.type())) {
                throw ApiException.unavailable("统计指标配置与约定不一致，请联系管理员");
            }
        }
        return rows;
    }

    private IndicatorRow indicator(String raw) {
        if (raw == null || raw.isBlank()) {
            throw ApiException.invalid("indicator", "请选择统计指标");
        }
        return dictionary().stream()
                .filter(row -> row.code().equals(raw))
                .findFirst()
                .orElseThrow(() -> ApiException.invalid("indicator", "统计指标不存在"));
    }

    private Computed compute(Period period) {
        Map<String, Long> values = new LinkedHashMap<>();
        Map<String, String> failureSources = new LinkedHashMap<>();

        try {
            var counts = inbound.count(period.from(), period.to().plusDays(1));
            values.put("PERIOD_INBOUND", counts.arrivals());
            values.put("PERIOD_RETURN_COMPLETED", counts.completedReturns());
            values.put("CURRENT_PENDING_PICKUP", counts.currentPending());
        } catch (RuntimeException error) {
            fail(failureSources, INBOUND, error,
                    "PERIOD_INBOUND", "PERIOD_RETURN_COMPLETED", "CURRENT_PENDING_PICKUP");
        }
        try {
            var counts = student.count(period.from(), period.to());
            values.put("PERIOD_PICKUP", counts.pickups());
            values.put("PERIOD_EFFECTIVE_REFUSAL", counts.effectiveRefusals());
        } catch (RuntimeException error) {
            fail(failureSources, STUDENT, error, "PERIOD_PICKUP", "PERIOD_EFFECTIVE_REFUSAL");
        }
        try {
            var counts = shipments.count(period.from(), period.to());
            values.put("PERIOD_DISPATCH", counts.dispatchedCount());
            values.put("PERIOD_SHIPMENT_CANCEL", counts.cancelledCount());
        } catch (RuntimeException error) {
            fail(failureSources, SHIPMENT, error, "PERIOD_DISPATCH", "PERIOD_SHIPMENT_CANCEL");
        }
        return new Computed(values, failureSources);
    }

    private static void fail(
            Map<String, String> failureSources, String source, RuntimeException error, String... codes) {
        LOG.warn("statistic source failed source={} type={}", source,
                error.getClass().getSimpleName());
        for (String code : codes) failureSources.put(code, source);
    }

    private static Period period(String from, String to) {
        LocalDate start = date(from, "from");
        LocalDate end = date(to, "to");
        if (start.isAfter(end)) {
            throw ApiException.invalid("to", "结束日期不得早于起始日期");
        }
        return new Period(start, end);
    }

    private static LocalDate date(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            throw ApiException.invalid(field, "请选择统计日期");
        }
        try {
            return LocalDate.parse(raw);
        } catch (DateTimeParseException invalid) {
            throw ApiException.invalid(field, "日期格式须为YYYY-MM-DD");
        }
    }

    private static int page(String raw) {
        return raw == null || raw.isBlank() ? 1 : Inputs.pageValue(raw, "page", Integer.MAX_VALUE);
    }

    private static int size(String raw) {
        return raw == null || raw.isBlank() ? 20 : Inputs.pageValue(raw, "size", 100);
    }

    private OffsetDateTime now() {
        return clock.instant().atOffset(SHANGHAI).withNano(0);
    }

    private static Indicator toIndicator(IndicatorRow row) {
        return new Indicator(
                row.code(), row.name(), row.type(), row.unit(), row.caliberText(), row.sortNo());
    }

    private record Computed(Map<String, Long> values, Map<String, String> failureSources) {
        String failedSource(String code) {
            return failureSources.get(code);
        }
    }

    private record PageView(List<DetailItem> items, long total) {
        @FunctionalInterface
        private interface Getter<T, R> {
            R get(T item);
        }

        private static <T> PageView from(
                InboundStatistics.Page<T> page,
                String eventType,
                Getter<T, String> recordNo,
                Getter<T, String> trackingNo,
                Getter<T, OffsetDateTime> eventTime,
                Getter<T, String> status,
                Getter<T, String> companyId,
                Getter<T, String> companyName) {
            return map(page.items(), page.total(), eventType, recordNo, trackingNo, eventTime, status,
                    companyId, companyName);
        }

        private static <T> PageView from(
                StudentStatistics.Page<T> page,
                String eventType,
                Getter<T, String> recordNo,
                Getter<T, String> trackingNo,
                Getter<T, OffsetDateTime> eventTime,
                Getter<T, String> status,
                Getter<T, String> companyId,
                Getter<T, String> companyName) {
            return map(page.items(), page.total(), eventType, recordNo, trackingNo, eventTime, status,
                    companyId, companyName);
        }

        private static <T> PageView from(
                ShipmentStatistics.Page<T> page,
                String eventType,
                Getter<T, String> recordNo,
                Getter<T, String> trackingNo,
                Getter<T, OffsetDateTime> eventTime,
                Getter<T, String> status,
                Getter<T, String> companyId,
                Getter<T, String> companyName) {
            return map(page.items(), page.total(), eventType, recordNo, trackingNo, eventTime, status,
                    companyId, companyName);
        }

        private static <T> PageView map(
                List<T> rows,
                long total,
                String eventType,
                Getter<T, String> recordNo,
                Getter<T, String> trackingNo,
                Getter<T, OffsetDateTime> eventTime,
                Getter<T, String> status,
                Getter<T, String> companyId,
                Getter<T, String> companyName) {
            return new PageView(
                    rows.stream()
                            .map(
                                    row ->
                                            new DetailItem(
                                                    recordNo.get(row),
                                                    trackingNo == null ? null : trackingNo.get(row),
                                                    eventType,
                                                    eventTime.get(row),
                                                    status.get(row),
                                                    companyId == null ? null : companyId.get(row),
                                                    companyName == null ? null : companyName.get(row)))
                            .toList(),
                    total);
        }
    }
}
