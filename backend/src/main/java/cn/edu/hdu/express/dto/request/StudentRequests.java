package cn.edu.hdu.express.dto.request;

public final class StudentRequests {
    private StudentRequests() {}

    public record DirectPickup(String submissionId, String pickupCode, String phoneSuffix) {
        @Override public String toString() { return "DirectPickup[redacted]"; }
    }

    public record Pickup(Long version, String pickupCode, String phoneSuffix) {
        @Override public String toString() { return "Pickup[redacted]"; }
    }

    public record Refuse(Long version, String reason) {}
    public record Withdraw(Long version) {}
}
