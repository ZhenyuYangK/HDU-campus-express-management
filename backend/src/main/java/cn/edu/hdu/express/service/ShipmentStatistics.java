package cn.edu.hdu.express.service;

import cn.edu.hdu.express.repository.ShipmentRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** LOG-004-08: REQ-004内部只读统计来源，按UTC+08:00自然日左闭右开返回期间寄出量、寄件取消量及脱敏明细。 */
@Service
@Transactional(readOnly = true)
public class ShipmentStatistics {
    private final ShipmentRepository shipments;

    public ShipmentStatistics(ShipmentRepository shipments) {
        this.shipments = shipments;
    }

    public record Counts(long dispatchedCount, long cancelledCount) {}

    public record DispatchedItem(
            String applicationNo,
            String trackingNo,
            String eventType,
            OffsetDateTime dispatchedAt,
            String shipmentStatus,
            String companyId,
            String companyName) {}

    public record CancelledItem(
            String applicationNo,
            String eventType,
            String cancelMethod,
            OffsetDateTime cancelledAt,
            String shipmentStatus) {}

    public record Page<T>(List<T> items, long total) {}

    public Counts count(LocalDate startDate, LocalDate endDate) {
        validateRange(startDate, endDate);
        var start = startDate.atStartOfDay();
        var endExclusive = endDate.plusDays(1).atStartOfDay();
        return new Counts(
                shipments.countDispatched(start, endExclusive),
                shipments.countCancelled(start, endExclusive));
    }

    public List<DispatchedItem> dispatchedDetails(LocalDate startDate, LocalDate endDate) {
        validateRange(startDate, endDate);
        return shipments.dispatchedDetails(
                startDate.atStartOfDay(), endDate.plusDays(1).atStartOfDay());
    }

    public List<CancelledItem> cancelledDetails(LocalDate startDate, LocalDate endDate) {
        validateRange(startDate, endDate);
        return shipments.cancelledDetails(
                startDate.atStartOfDay(), endDate.plusDays(1).atStartOfDay());
    }

    public Page<DispatchedItem> dispatchedPage(
            LocalDate startDate, LocalDate endDate, int limit, long offset) {
        validateRange(startDate, endDate);
        var start = startDate.atStartOfDay();
        var endExclusive = endDate.plusDays(1).atStartOfDay();
        return new Page<>(
                shipments.dispatchedDetails(start, endExclusive, limit, offset),
                shipments.countDispatched(start, endExclusive));
    }

    public Page<CancelledItem> cancelledPage(
            LocalDate startDate, LocalDate endDate, int limit, long offset) {
        validateRange(startDate, endDate);
        var start = startDate.atStartOfDay();
        var endExclusive = endDate.plusDays(1).atStartOfDay();
        return new Page<>(
                shipments.cancelledDetails(start, endExclusive, limit, offset),
                shipments.countCancelled(start, endExclusive));
    }

    private static void validateRange(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null || startDate.isAfter(endDate)) {
            throw new IllegalArgumentException("统计日期区间无效");
        }
    }
}
