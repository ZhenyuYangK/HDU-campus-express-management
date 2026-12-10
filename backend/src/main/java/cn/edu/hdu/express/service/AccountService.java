package cn.edu.hdu.express.service;

import cn.edu.hdu.express.common.exception.ApiException;
import cn.edu.hdu.express.common.validation.Inputs;
import cn.edu.hdu.express.dto.request.AccountRequests;
import cn.edu.hdu.express.dto.response.AccountResponses;
import cn.edu.hdu.express.entity.Account;
import cn.edu.hdu.express.entity.Role;
import cn.edu.hdu.express.repository.AccountRepository;
import cn.edu.hdu.express.service.SessionAccess.Principal;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class AccountService {
    private final AccountRepository accounts;
    private final SessionAccess sessions;
    private final PasswordEncoder passwords;
    private final Clock clock;
    private final String dummyHash;

    public record Authentication(AccountResponses.Current account, Principal principal) {}
    public record LoginResult(Authentication authentication, ApiException failure) {}
    public record PasswordChange(Authentication authentication, Principal previous) {}

    public AccountService(AccountRepository accounts, SessionAccess sessions, PasswordEncoder passwords, Clock clock) {
        this.accounts = accounts;
        this.sessions = sessions;
        this.passwords = passwords;
        this.clock = clock;
        this.dummyHash = passwords.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public LoginResult login(AccountRequests.Login input) {
        String identifier = Inputs.identifier(input.identifier());
        String password = Inputs.password(input.password(), "password");
        var account = accounts.lockByLogin(identifier).orElse(null);
        if (account == null) {
            passwords.matches(password, dummyHash);
            return badCredentials();
        }
        var now = LocalDateTime.now(clock);
        if (account.blockedUntil() != null && now.isBefore(account.blockedUntil())) return paused();
        if (passwords.matches(password, account.passwordHash())) {
            accounts.attempts(account.id(), 0, null);
            return new LoginResult(authenticated(account), null);
        }
        int count = account.blockedUntil() == null ? account.failedLoginCount() + 1 : 1;
        accounts.attempts(account.id(), count, count >= 5 ? now.plusMinutes(5) : null);
        return count >= 5 ? paused() : badCredentials();
    }

    private static LoginResult badCredentials() {
        return new LoginResult(null, ApiException.unauthenticated("账号、绑定手机号或密码不匹配"));
    }

    private static LoginResult paused() {
        return new LoginResult(null, ApiException.conflict("密码连续输错5次，账号已暂停登录，请在5分钟暂停期结束后重试"));
    }

    private static Authentication authenticated(Account account) {
        return new Authentication(AccountResponses.Current.from(account), Principal.from(account));
    }

    public AccountResponses.Current current(Principal principal) {
        return AccountResponses.Current.from(sessions.require(principal, false, true));
    }

    @Transactional
    public AccountResponses.Current create(Principal actor, AccountRequests.Create input) {
        sessions.require(actor, true, false, Role.admin);
        return insertAccount(input);
    }

    private AccountResponses.Current insertAccount(AccountRequests.Create input) {
        var role = Inputs.role(input.role());
        var number = Inputs.accountNumber(input.accountNo(), role);
        var name = Inputs.name(input.accountName(), "accountName");
        var phone = Inputs.phone(input.boundPhone(), "boundPhone");
        var hash = passwords.encode(Inputs.password(input.initialPassword(), "initialPassword"));
        try {
            var id = accounts.insert(number, name, phone, hash, role);
            return new AccountResponses.Current(id, number, role, true);
        } catch (DuplicateKeyException error) {
            if (error.getMessage().contains("uq_account_no")) throw ApiException.conflict("accountNo", "账号已被占用");
            if (error.getMessage().contains("uq_account_bound_phone")) {
                throw ApiException.conflict("boundPhone", "绑定手机号已被占用");
            }
            throw ApiException.conflict("账号或绑定手机号已被占用");
        }
    }

    @Transactional
    public boolean bootstrap(AccountRequests.Create input) {
        if (accounts.exists()) return false;
        insertAccount(input);
        return true;
    }

    @Transactional(readOnly = true)
    public AccountResponses.Page list(int page, int size) {
        long total = accounts.count();
        var items = accounts.list(size, ((long) page - 1) * size).stream().map(AccountResponses.Summary::from).toList();
        return new AccountResponses.Page(items, page, size, total);
    }

    public AccountResponses.Identity identity(String accountId) {
        return accounts.get(accountId, false).map(AccountResponses.Identity::from)
                .orElseThrow(() -> ApiException.missing("目标账号不存在"));
    }

    @Transactional
    public PasswordChange changePassword(Principal actor, AccountRequests.ChangePassword input) {
        var account = sessions.require(actor, true, true);
        if (!account.mustChangePassword()) {
            String oldPassword = Inputs.password(input.oldPassword(), "oldPassword");
            if (!passwords.matches(oldPassword, account.passwordHash())) {
                throw ApiException.invalid("oldPassword", "原密码不正确");
            }
        }
        String hash = replacement(input.newPassword(), "newPassword", account);
        accounts.password(account.id(), hash, false);
        return new PasswordChange(authenticated(accounts.get(account.id(), false).orElseThrow()), actor);
    }

    @Transactional
    public Principal reset(Principal actor, String accountId, AccountRequests.Reset input) {
        sessions.require(actor, true, false, Role.admin);
        var target = checkedIdentity(accountId, input.identity());
        var hash = replacement(input.temporaryPassword(), "temporaryPassword", target);
        accounts.password(target.id(), hash, true);
        return Principal.from(target);
    }

    @Transactional
    public void changePhone(Principal actor, String accountId, AccountRequests.PhoneChange input) {
        sessions.require(actor, true, false, Role.admin);
        var target = checkedIdentity(accountId, input.identity());
        var phone = Inputs.phone(input.newPhone(), "newPhone");
        try {
            accounts.phone(target.id(), phone);
        } catch (DuplicateKeyException error) {
            throw ApiException.conflict("newPhone", "新手机号已被其他账号占用");
        }
    }

    private Account checkedIdentity(String id, AccountRequests.Identity identity) {
        var account = accounts.get(id, true).orElseThrow(() -> ApiException.missing("目标账号不存在"));
        if (identity == null || !identity.confirmed()) {
            throw ApiException.invalid("identity", "请先完成线下身份核对");
        }
        if (!account.number().equals(identity.accountNo()) || !account.name().equals(identity.accountName())
                || !account.phone().equals(identity.boundPhone())) {
            throw ApiException.conflict("identity", "身份资料已变更，请刷新后重新核对");
        }
        return account;
    }

    private String replacement(String input, String field, Account account) {
        var password = Inputs.password(input, field);
        if (passwords.matches(password, account.passwordHash())) {
            throw ApiException.invalid(field, field.equals("newPassword")
                    ? "新密码必须与当前密码不同" : "临时密码必须与目标账号当前密码不同");
        }
        return passwords.encode(password);
    }
}
