package cn.edu.hdu.express.repository;

import cn.edu.hdu.express.entity.Account;
import cn.edu.hdu.express.entity.Role;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class AccountRepository {
    private static final String READ = """
            SELECT account_id, account_no, account_name, bound_phone, password_hash, role_code,
                   must_change_password, failed_login_count, login_blocked_until FROM account
            """;
    private static final RowMapper<Account> MAP = (row, index) -> new Account(
            row.getString("account_id"), row.getString("account_no"), row.getString("account_name"),
            row.getString("bound_phone"), row.getString("password_hash"), Role.valueOf(row.getString("role_code")),
            row.getBoolean("must_change_password"), row.getInt("failed_login_count"),
            row.getObject("login_blocked_until", LocalDateTime.class));

    private final JdbcTemplate jdbc;

    public AccountRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Account> get(String id, boolean lock) {
        return jdbc.query(READ + " WHERE account_id = CAST(? AS UNSIGNED)" + (lock ? " FOR UPDATE" : ""), MAP, id)
                .stream().findFirst();
    }

    public Optional<Account> lockByLogin(String identifier) {
        String field = identifier.length() == 11 ? "bound_phone" : "account_no";
        return jdbc.query(READ + " WHERE " + field + " = ? FOR UPDATE", MAP, identifier).stream().findFirst();
    }

    public boolean exists() {
        return !jdbc.queryForList("SELECT account_id FROM account ORDER BY account_id LIMIT 1 FOR UPDATE").isEmpty();
    }

    public long count() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM account", Long.class);
    }

    public List<Account> list(int limit, long offset) {
        return jdbc.query(READ + " ORDER BY account_no LIMIT ? OFFSET ?", MAP, limit, offset);
    }

    public String insert(String number, String name, String phone, String hash, Role role) {
        var key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("""
                    INSERT INTO account(account_no, account_name, bound_phone, password_hash, role_code)
                    VALUES (?, ?, ?, ?, ?)
                    """, Statement.RETURN_GENERATED_KEYS);
            statement.setString(1, number);
            statement.setString(2, name);
            statement.setString(3, phone);
            statement.setString(4, hash);
            statement.setString(5, role.name());
            return statement;
        }, key);
        return key.getKey().toString();
    }

    public void attempts(String id, int count, LocalDateTime until) {
        jdbc.update("""
                UPDATE account SET failed_login_count = ?, login_blocked_until = ?
                WHERE account_id = CAST(? AS UNSIGNED)
                """, count, until, id);
    }

    public void password(String id, String hash, boolean forceChange) {
        jdbc.update("""
                UPDATE account SET password_hash = ?, must_change_password = ?,
                    failed_login_count = 0, login_blocked_until = NULL
                WHERE account_id = CAST(? AS UNSIGNED)
                """, hash, forceChange, id);
    }

    public void phone(String id, String phone) {
        jdbc.update("UPDATE account SET bound_phone = ? WHERE account_id = CAST(? AS UNSIGNED)", phone, id);
    }
}
