package cn.edu.hdu.express.service;

import cn.edu.hdu.express.repository.StudentRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** REQ-003内部只读统计：取件完成与当前有效拒收均按东八区自然日左闭右开读取。 */
@Service
@Transactional(readOnly = true)
public class StudentStatistics {
    private final StudentRepository records;

    public StudentStatistics(StudentRepository records) {
        this.records = records;
    }

    public record Counts(long pickups, long effectiveRefusals) {}

    public record PickupItem(
            String inboundNo,
            String trackingNo,
            OffsetDateTime pickedUpAt,
            String status,
            String companyId,
            String companyName) {}

    public record RefusalItem(
            String requestNo,
            String trackingNo,
            OffsetDateTime requestedAt,
            String status,
            String companyId,
            String companyName) {}

    public record Page<T>(List<T> items, long total) {}

    public Counts count(LocalDate from, LocalDate to) {
        var range = range(from, to);
        return new Counts(
                records.pickups(range.start(), range.end()),
                records.effectiveRefusals(range.start(), range.end()));
    }

    public Page<PickupItem> pickupPage(
            LocalDate from, LocalDate to, int limit, long offset) {
        var range = range(from, to);
        return new Page<>(
                records.pickupDetails(range.start(), range.end(), limit, offset),
                records.pickups(range.start(), range.end()));
    }

    public Page<RefusalItem> refusalPage(
            LocalDate from, LocalDate to, int limit, long offset) {
        var range = range(from, to);
        return new Page<>(
                records.refusalDetails(range.start(), range.end(), limit, offset),
                records.effectiveRefusals(range.start(), range.end()));
    }

    private record Range(java.time.LocalDateTime start, java.time.LocalDateTime end) {}

    private static Range range(LocalDate from, LocalDate to) {
        if (from == null || to == null || from.isAfter(to)) {
            throw new IllegalArgumentException("统计日期区间无效");
        }
        return new Range(from.atStartOfDay(), to.plusDays(1).atStartOfDay());
    }
}
