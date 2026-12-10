package cn.edu.hdu.express.controller;

import cn.edu.hdu.express.common.response.ApiResponse;
import cn.edu.hdu.express.common.validation.Inputs;
import cn.edu.hdu.express.config.Access;
import cn.edu.hdu.express.dto.request.AccountRequests;
import cn.edu.hdu.express.dto.response.AccountResponses;
import cn.edu.hdu.express.entity.Role;
import cn.edu.hdu.express.service.AccountService;
import cn.edu.hdu.express.service.SessionAccess;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@Access(roles = Role.admin)
public class AccountController {
    private final AccountService accounts;
    private final SessionAccess sessions;
    private final boolean secureCookie;

    public AccountController(AccountService accounts, SessionAccess sessions,
                             @Value("${EXPRESS_SECURE_COOKIE:false}") boolean secureCookie) {
        this.accounts = accounts;
        this.sessions = sessions;
        this.secureCookie = secureCookie;
    }

    @PostMapping(path = "/sessions", consumes = "application/json")
    @Access(anonymous = true)
    public ApiResponse<AccountResponses.Current> login(HttpServletRequest request,
                                                        @RequestBody AccountRequests.Login input) {
        var result = accounts.login(input);
        if (result.failure() != null) throw result.failure();
        sessions.replace(request, result.authentication().principal());
        return ApiResponse.ok(request, result.authentication().account());
    }

    @GetMapping("/sessions/current")
    @Access(allowPasswordChangeRequired = true)
    public ApiResponse<AccountResponses.Current> current(HttpServletRequest request) {
        return ApiResponse.ok(request, accounts.current(sessions.principal(request)));
    }

    @DeleteMapping("/sessions/current")
    @Access(allowPasswordChangeRequired = true)
    public ApiResponse<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        sessions.logout(request);
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from("EXPRESS_SESSION", "")
                .httpOnly(true).secure(secureCookie).sameSite("Lax").path("/").maxAge(0).build().toString());
        return ApiResponse.ok(request, null);
    }

    @PutMapping(path = "/accounts/current/password", consumes = "application/json")
    @Access(allowPasswordChangeRequired = true)
    public ApiResponse<AccountResponses.Current> changePassword(HttpServletRequest request,
                                                                 @RequestBody AccountRequests.ChangePassword input) {
        var changed = accounts.changePassword(sessions.principal(request), input);
        sessions.revoke(changed.previous());
        sessions.replace(request, changed.authentication().principal());
        return ApiResponse.ok(request, changed.authentication().account());
    }

    @GetMapping("/accounts")
    public ApiResponse<AccountResponses.Page> list(HttpServletRequest request,
                                                   @RequestParam(required = false) String page,
                                                   @RequestParam(required = false) String size) {
        return ApiResponse.ok(request, accounts.list(page == null ? 1 : Inputs.pageValue(page, "page", Integer.MAX_VALUE),
                size == null ? 20 : Inputs.pageValue(size, "size", 100)));
    }

    @PostMapping(path = "/accounts", consumes = "application/json")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AccountResponses.Current> create(HttpServletRequest request,
                                                         @RequestBody AccountRequests.Create input) {
        return ApiResponse.ok(request, accounts.create(sessions.principal(request), input));
    }

    @GetMapping("/accounts/{accountId}/identity")
    public ApiResponse<AccountResponses.Identity> identity(HttpServletRequest request, @PathVariable String accountId) {
        return ApiResponse.ok(request, accounts.identity(Inputs.id(accountId, "accountId")));
    }

    @PostMapping(path = "/accounts/{accountId}/password-reset", consumes = "application/json")
    public ApiResponse<Void> reset(HttpServletRequest request, @PathVariable String accountId,
                                   @RequestBody AccountRequests.Reset input) {
        var previous = accounts.reset(sessions.principal(request), Inputs.id(accountId, "accountId"), input);
        sessions.revoke(previous);
        return ApiResponse.ok(request, null);
    }

    @PutMapping(path = "/accounts/{accountId}/bound-phone", consumes = "application/json")
    public ApiResponse<Void> changePhone(HttpServletRequest request, @PathVariable String accountId,
                                         @RequestBody AccountRequests.PhoneChange input) {
        accounts.changePhone(sessions.principal(request), Inputs.id(accountId, "accountId"), input);
        return ApiResponse.ok(request, null);
    }
}
