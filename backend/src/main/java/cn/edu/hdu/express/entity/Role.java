package cn.edu.hdu.express.entity;

public enum Role {
    student("[0-9]{8}"), staff("staff[0-9]{3}"), admin("admin[0-9]{3}");

    private final String accountPattern;

    Role(String accountPattern) {
        this.accountPattern = accountPattern;
    }

    public boolean matchesAccount(String account) {
        return account.matches(accountPattern);
    }
}
