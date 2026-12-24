package cn.edu.hdu.express.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.OffsetDateTime;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record StudentParcel(
        String inboundNo, String companyName, String trackingNo, String status,
        OffsetDateTime arrivedAt, long version, String maskedName, String locationCode,
        String pickupCode, OffsetDateTime pickedUpAt, String requestNo, String refusalStatus,
        String reason, OffsetDateTime requestedAt, OffsetDateTime withdrawnAt,
        OffsetDateTime startedAt, OffsetDateTime completedAt, String returnNo,
        List<InboundResponses.Refusal> previousRequests) {
    @Override public String toString() { return "StudentParcel[" + inboundNo + "]"; }

    public record Summary(String inboundNo, String companyName, String trackingNo, String status,
                          OffsetDateTime arrivedAt, long version) {}

    public record Page(List<Summary> items, int page, int size, long total) {}
}
