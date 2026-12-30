package cn.edu.hdu.express.dto.response;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public final class StatisticResponses {
    private StatisticResponses() {}

    public record Period(LocalDate from, LocalDate to) {}

    public record Indicator(
            String code, String name, String type, String unit, String caliberText, int sortNo) {}

    public record Result(
            Indicator indicator, Long value, boolean available, String failedSource) {}

    public record Summary(
            Period period,
            OffsetDateTime queriedAt,
            OffsetDateTime generatedAt,
            boolean complete,
            List<String> failedSources,
            List<Result> indicators) {}

    public record DetailItem(
            String recordNo,
            String trackingNo,
            String eventType,
            OffsetDateTime eventTime,
            String status,
            String companyId,
            String companyName) {}

    public record Detail(
            Indicator indicator,
            Period period,
            OffsetDateTime queriedAt,
            OffsetDateTime generatedAt,
            List<DetailItem> items,
            int page,
            int size,
            long total) {}

    public record Reconciliation(
            Indicator indicator,
            Period period,
            OffsetDateTime queriedAt,
            OffsetDateTime generatedAt,
            boolean complete,
            List<String> failedSources,
            Long systemValue,
            long actualValue,
            Long difference) {}
}
