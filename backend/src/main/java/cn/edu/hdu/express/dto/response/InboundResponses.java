package cn.edu.hdu.express.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.OffsetDateTime;
import java.util.List;

public final class InboundResponses {
    private InboundResponses() {}

    public record Options(List<ReferenceResponses.Company> companies, List<String> locations) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record CandidateResult(
            boolean matched, String accountId, String maskedName, String maskedBoundPhone, long version) {}

    public record LinkEvent(
            String method, String linkStatus, String operator, OffsetDateTime eventTime) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Receipt(
            String inboundNo,
            String packageStatus,
            long version,
            String returnNo,
            String pickupCode,
            String locationCode,
            String linkStatus,
            Boolean changed,
            OffsetDateTime eventTime) {}

    public record Result(Receipt receipt, boolean created) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ReturnInfo(
            String returnNo,
            String returnSource,
            String returnReason,
            String reasonDetail,
            String returnDestination,
            String refusalRequestNo,
            OffsetDateTime startedAt,
            String startedBy,
            OffsetDateTime completedAt,
            String completedBy) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Row(
            String inboundNo,
            String companyId,
            String companyName,
            String trackingNo,
            String receiverName,
            String receiverPhone,
            String locationCode,
            String packageStatus,
            String linkStatus,
            OffsetDateTime arrivedAt,
            long version,
            ReturnInfo returnInfo) {}

    public record Page(List<Row> items, int page, int size, long total) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Check(Row open, Row lastClosed) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record History(
            String targetNo,
            String operator,
            OffsetDateTime correctedAt,
            String reason,
            String note,
            String field,
            String beforeValue,
            String afterValue,
            String previousAccountId,
            String newAccountId) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Refusal(
            String requestNo,
            String status,
            OffsetDateTime requestedAt,
            OffsetDateTime withdrawnAt,
            String reason) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Detail(
            Row record,
            String operator,
            String pickupCode,
            String previousInboundNo,
            String studentNo,
            String linkMethod,
            OffsetDateTime linkedAt,
            String linkedBy,
            List<LinkEvent> linkHistory,
            List<History> corrections,
            List<Refusal> refusals,
            OffsetDateTime pickedUpAt,
            boolean studentHistoryAvailable) {}
}
