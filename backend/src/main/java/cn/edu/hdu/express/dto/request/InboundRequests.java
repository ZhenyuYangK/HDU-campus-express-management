package cn.edu.hdu.express.dto.request;

public final class InboundRequests {
    private InboundRequests() {}

    public record Register(
            String submissionId,
            String companyId,
            String trackingNo,
            String receiverName,
            String receiverPhone,
            String locationCode,
            String previousInboundNo,
            Boolean sameParcel) {}

    public record Duplicate(
            String submissionId, String companyId, String trackingNo, Boolean isDuplicate) {}

    public record Candidate(String studentNo, String receiverPhone) {}

    public record Link(String submissionId, String studentNo, Boolean confirmed, Long version) {}

    public record Start(
            String submissionId,
            Long version,
            String returnReason,
            String reasonDetail,
            String returnDestination) {}

    public record Complete(String submissionId, Long version, Boolean handedOver) {}

    public record Correction(
            String submissionId,
            Long version,
            String reason,
            String field,
            String value,
            String expectedAccountId,
            String note) {}

    public record Filters(
            String packageStatus,
            String linkStatus,
            String keyword,
            String startDate,
            String endDate,
            String pendingOnly,
            String returnSource,
            String timeField,
            String page,
            String size) {}
}
