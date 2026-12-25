package cn.edu.hdu.express.dto.request;

public final class ShipmentRequests {
    private ShipmentRequests() {}

    public record Submit(
            String submitToken,
            String senderName,
            String senderPhone,
            String recipientName,
            String recipientPhone,
            String recipientAddress,
            String itemDescription) {}

    public record Filters(
            String shipmentStatus,
            String submittedFrom,
            String submittedTo,
            String keyword,
            String page,
            String size) {}

    public record Accept(Boolean verified) {}

    public record Dispatch(String companyId, String trackingNo, Boolean verified) {}

    public record Cancel(String cancelReason) {}

    public record Correction(
            String correctionType,
            String correctionReason,
            String correctionNote,
            String senderName,
            String senderPhone,
            String recipientName,
            String recipientPhone,
            String recipientAddress,
            String itemDescription) {}
}
