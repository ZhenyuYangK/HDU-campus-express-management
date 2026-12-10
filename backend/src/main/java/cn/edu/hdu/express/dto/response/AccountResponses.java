package cn.edu.hdu.express.dto.response;

import cn.edu.hdu.express.entity.Account;
import cn.edu.hdu.express.entity.Role;

import java.util.List;

public final class AccountResponses {
    private AccountResponses() {}

    public record Current(String accountId, String accountNo, Role role, boolean mustChangePassword) {
        public static Current from(Account account) {
            return new Current(account.id(), account.number(), account.role(), account.mustChangePassword());
        }
    }

    public record Summary(String accountId, String accountNo, String accountName, String boundPhone, Role role) {
        public static Summary from(Account account) {
            int end = account.name().offsetByCodePoints(0, 1);
            String name = end == account.name().length() ? "*" : account.name().substring(0, end) + "*";
            String phone = account.phone().substring(0, 3) + "****" + account.phone().substring(7);
            return new Summary(account.id(), account.number(), name, phone, account.role());
        }
    }

    public record Page(List<Summary> items, int page, int size, long total) {}

    public record Identity(String accountId, String accountNo, String accountName, String boundPhone) {
        public static Identity from(Account account) {
            return new Identity(account.id(), account.number(), account.name(), account.phone());
        }
    }
}
