package cn.edu.hdu.express.service;

import cn.edu.hdu.express.repository.InboundRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** REQ-002内部只读统计。入库和完成退件按东八区自然日，待取是查询时点存量。 */
@Service
@Transactional(readOnly = true)
public class InboundStatistics {
    private final InboundRepository records;

    public InboundStatistics(InboundRepository records) {
        this.records = records;
    }

    public record Counts(long arrivals, long completedReturns, long currentPending) {}

    public record InboundItem(
            String inboundNo,
            String trackingNo,
            OffsetDateTime arrivedAt,
            String status,
            String companyId,
            String companyName) {}

    public record ReturnItem(
            String returnNo,
            String trackingNo,
            String returnSource,
            OffsetDateTime completedAt,
            String status,
            String companyId,
            String companyName) {}

    public record Page<T>(List<T> items, long total) {}

    public Counts count(LocalDate from, LocalDate untilExclusive) {
        if (from == null || untilExclusive == null || !from.isBefore(untilExclusive)) {
            throw new IllegalArgumentException("统计日期区间无效");
        }
        var start = from.atStartOfDay();
        var end = untilExclusive.atStartOfDay();
        return new Counts(
                records.arrivals(start, end),
                records.completedReturns(start, end),
                records.pendingCount());
    }

    public Page<InboundItem> inboundPage(
            LocalDate from, LocalDate untilExclusive, int limit, long offset) {
        if (from == null || untilExclusive == null || !from.isBefore(untilExclusive)) {
            throw new IllegalArgumentException("统计日期区间无效");
        }
        var start = from.atStartOfDay();
        var end = untilExclusive.atStartOfDay();
        return new Page<>(records.inboundDetails(start, end, limit, offset),
                records.arrivals(start, end));
    }

    public Page<ReturnItem> returnPage(
            LocalDate from, LocalDate untilExclusive, int limit, long offset) {
        if (from == null || untilExclusive == null || !from.isBefore(untilExclusive)) {
            throw new IllegalArgumentException("统计日期区间无效");
        }
        var start = from.atStartOfDay();
        var end = untilExclusive.atStartOfDay();
        return new Page<>(records.returnDetails(start, end, limit, offset),
                records.completedReturns(start, end));
    }

    public Page<InboundItem> pendingPage(int limit, long offset) {
        return new Page<>(records.pendingDetails(limit, offset), records.pendingCount());
    }
}
