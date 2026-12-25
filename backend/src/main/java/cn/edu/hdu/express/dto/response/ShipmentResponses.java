package cn.edu.hdu.express.dto.response;

import cn.edu.hdu.express.dto.response.ReferenceResponses.Company;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.OffsetDateTime;
import java.util.List;

public final class ShipmentResponses {
    private ShipmentResponses() {}

    public record Options(List<Company> companies) {}

    public record Summary(
            String applicationNo,
            String applicantAccountNo,
            String shipmentStatus,
            String senderName,
            String senderPhone,
            String recipientName,
            String recipientPhone,
            String itemDescription,
            OffsetDateTime submittedAt,
            String companyId,
            String companyName,
            String trackingNo,
            OffsetDateTime dispatchedAt,
            String cancelMethod,
            OffsetDateTime cancelledAt) {}

    public record Page(List<Summary> items, int page, int size, long total) {}

    public record CorrectionItem(String fieldCode, String oldValue, String newValue) {}

    public record CorrectionRecord(
            String correctionId,
            String correctionType,
            String statusAtCorrection,
            String correctionReason,
            String correctionNote,
            String correctedBy,
            OffsetDateTime correctedAt,
            @JsonInclude(JsonInclude.Include.NON_NULL) List<CorrectionItem> items) {}

    public record Detail(
            String applicationNo,
            String applicantAccountNo,
            String shipmentStatus,
            String senderName,
            String senderPhone,
            String recipientName,
            String recipientPhone,
            String recipientAddress,
            String itemDescription,
            OffsetDateTime submittedAt,
            String acceptedBy,
            OffsetDateTime acceptedAt,
            String companyId,
            String companyName,
            String trackingNo,
            String dispatchedBy,
            OffsetDateTime dispatchedAt,
            String cancelMethod,
            String cancelledBy,
            OffsetDateTime cancelledAt,
            String cancelReason,
            List<CorrectionRecord> corrections) {}

    public record SubmitResult(Detail detail, boolean created) {}
}
