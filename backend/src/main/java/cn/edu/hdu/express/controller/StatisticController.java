package cn.edu.hdu.express.controller;

import cn.edu.hdu.express.common.response.ApiResponse;
import cn.edu.hdu.express.config.Access;
import cn.edu.hdu.express.dto.request.StatisticRequests.*;
import cn.edu.hdu.express.dto.response.StatisticResponses.*;
import cn.edu.hdu.express.entity.Role;
import cn.edu.hdu.express.service.SessionAccess;
import cn.edu.hdu.express.service.StatisticService;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/statistics")
@Access(roles = {Role.staff, Role.admin})
public class StatisticController {
    private final StatisticService service;
    private final SessionAccess sessions;

    public StatisticController(StatisticService service, SessionAccess sessions) {
        this.service = service;
        this.sessions = sessions;
    }

    @GetMapping
    public ApiResponse<Summary> summary(HttpServletRequest req, @ModelAttribute Filters filters) {
        return ApiResponse.ok(req, service.summary(sessions.principal(req), filters));
    }

    @GetMapping("/details")
    public ApiResponse<Detail> details(
            HttpServletRequest req, @ModelAttribute DetailFilters filters) {
        return ApiResponse.ok(req, service.detail(sessions.principal(req), filters));
    }

    @PostMapping("/reconciliation-checks")
    public ApiResponse<Reconciliation> check(
            HttpServletRequest req, @RequestBody ReconciliationInput input) {
        return ApiResponse.ok(req, service.check(sessions.principal(req), input));
    }
}
