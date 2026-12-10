package cn.edu.hdu.express.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;

public final class AccountRequests {
    private AccountRequests() {}

    public record Login(String identifier, @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String password) {}

    public record Create(String accountNo, String accountName, String boundPhone, String role,
                         @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String initialPassword) {}

    public record ChangePassword(@JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String oldPassword,
                                 @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String newPassword) {}

    public record Identity(String accountNo, String accountName, String boundPhone, boolean confirmed) {}

    public record Reset(Identity identity,
                        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String temporaryPassword) {}

    public record PhoneChange(Identity identity, String newPhone) {}
}
