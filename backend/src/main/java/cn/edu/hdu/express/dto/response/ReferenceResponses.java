package cn.edu.hdu.express.dto.response;

import java.util.List;

public final class ReferenceResponses {
    private ReferenceResponses() {}

    public record Company(String companyId, String companyName) {}
    public record Items<T>(List<T> items) {}
    public record DeleteConfirmation(String confirmation) {}
}
