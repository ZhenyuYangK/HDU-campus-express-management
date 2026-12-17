package cn.edu.hdu.express.service;

import cn.edu.hdu.express.repository.InboundRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/** REQ-002内部只读统计。入库和完成退件按东八区自然日，待取是查询时点存量。 */
@Service
@Transactional(readOnly = true)
public class InboundStatistics {
    private final InboundRepository records;

    public InboundStatistics(InboundRepository records) {
        this.records = records;
    }

    public record Counts(long arrivals, long completedReturns, long currentPending) {}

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
}
