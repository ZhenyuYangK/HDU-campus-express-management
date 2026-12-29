package cn.edu.hdu.express.dto.request;

public final class StatisticRequests {
    private StatisticRequests() {}

    public record Filters(String from, String to) {}

    public record DetailFilters(String indicator, String from, String to, String page, String size) {}

    public record ReconciliationInput(
            String indicatorCode, String from, String to, Long actualValue) {}
}
