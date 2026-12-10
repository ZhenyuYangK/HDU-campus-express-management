package cn.edu.hdu.express.service;

import cn.edu.hdu.express.common.exception.ApiException;
import cn.edu.hdu.express.entity.Account;
import cn.edu.hdu.express.entity.Role;
import cn.edu.hdu.express.repository.AccountRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpSessionEvent;
import jakarta.servlet.http.HttpSessionListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class SessionAccess implements HttpSessionListener {
    private final ConcurrentHashMap<HttpSession, Principal> authenticated = new ConcurrentHashMap<>();
    private final AccountRepository accounts;

    public record Principal(String accountId, String credentialVersion) {
        public static Principal from(Account account) {
            try {
                var digest = MessageDigest.getInstance("SHA-256");
                var version = digest.digest(account.passwordHash().getBytes(StandardCharsets.US_ASCII));
                return new Principal(account.id(), Base64.getEncoder().encodeToString(version));
            } catch (NoSuchAlgorithmException error) {
                throw new IllegalStateException(error);
            }
        }
    }

    public SessionAccess(AccountRepository accounts) {
        this.accounts = accounts;
    }

    public void replace(HttpServletRequest request, Principal principal) {
        logout(request);
        var session = request.getSession(true);
        authenticated.put(session, principal);
    }

    public void logout(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session != null) invalidate(session);
    }

    public Principal principal(HttpServletRequest request) {
        var session = request.getSession(false);
        var principal = session == null ? null : authenticated.get(session);
        if (principal == null) throw ApiException.unauthenticated("请先登录");
        return principal;
    }

    public Account require(Principal principal, boolean lock, boolean allowChange, Role... roles) {
        var account = accounts.get(principal.accountId(), lock)
                .orElseThrow(() -> ApiException.unauthenticated("会话已失效，请重新登录"));
        if (!Principal.from(account).equals(principal)) {
            throw ApiException.unauthenticated("会话已失效，请重新登录");
        }
        if (!allowChange && account.mustChangePassword()) {
            throw ApiException.forbidden("请先修改密码");
        }
        if (roles.length > 0 && !java.util.Arrays.asList(roles).contains(account.role())) {
            throw ApiException.forbidden("当前角色无权办理此操作");
        }
        return account;
    }

    public void revoke(Principal previous) {
        authenticated.forEach((session, principal) -> {
            if (Objects.equals(principal, previous)) invalidate(session);
        });
    }

    @Override
    public void sessionDestroyed(HttpSessionEvent event) {
        authenticated.remove(event.getSession());
    }

    private void invalidate(HttpSession session) {
        authenticated.remove(session);
        try {
            session.invalidate();
        } catch (IllegalStateException alreadyInvalidated) {
            // A simultaneous logout or expiry may have finished invalidation.
        }
    }
}
