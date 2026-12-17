package cn.edu.hdu.express.controller;

import cn.edu.hdu.express.common.response.ApiResponse;
import cn.edu.hdu.express.config.Access;
import cn.edu.hdu.express.dto.request.InboundRequests.*;
import cn.edu.hdu.express.dto.response.InboundResponses.*;
import cn.edu.hdu.express.entity.Role;
import cn.edu.hdu.express.service.InboundService;
import cn.edu.hdu.express.service.SessionAccess;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@Access(roles = Role.staff)
public class InboundController {
    private final InboundService service;
    private final SessionAccess sessions;

    public InboundController(InboundService service, SessionAccess sessions) {
        this.service = service;
        this.sessions = sessions;
    }

    private ResponseEntity<ApiResponse<Receipt>> reply(HttpServletRequest req, Result result) {
        return ResponseEntity.status(result.created() ? 201 : 200)
                .body(ApiResponse.ok(req, result.receipt()));
    }

    @GetMapping("/inbounds/options")
    public ApiResponse<Options> options(HttpServletRequest req) {
        return ApiResponse.ok(req, service.options(sessions.principal(req)));
    }

    @GetMapping("/inbounds/check")
    public ApiResponse<Check> check(
            HttpServletRequest req,
            @RequestParam String companyId,
            @RequestParam String trackingNo) {
        return ApiResponse.ok(req, service.check(sessions.principal(req), companyId, trackingNo));
    }

    @GetMapping("/inbounds")
    @Access(roles = {Role.staff, Role.admin})
    public ApiResponse<Page> list(HttpServletRequest req, @ModelAttribute Filters filters) {
        return ApiResponse.ok(req, service.list(sessions.principal(req), filters));
    }

    @GetMapping("/inbounds/{inboundNo}")
    @Access(roles = {Role.staff, Role.admin})
    public ApiResponse<Detail> detail(HttpServletRequest req, @PathVariable String inboundNo) {
        return ApiResponse.ok(req, service.detail(sessions.principal(req), inboundNo));
    }

    @PostMapping("/inbounds")
    public ResponseEntity<ApiResponse<Receipt>> register(
            HttpServletRequest req, @RequestBody Register input) {
        return reply(req, service.register(sessions.principal(req), input));
    }

    @PostMapping("/inbounds/{inboundNo}/duplicate-confirmations")
    public ResponseEntity<ApiResponse<Receipt>> confirm(
            HttpServletRequest req, @PathVariable String inboundNo, @RequestBody Duplicate input) {
        return reply(req, service.confirm(sessions.principal(req), inboundNo, input));
    }

    @PostMapping("/inbounds/{inboundNo}/candidate")
    public ApiResponse<CandidateResult> preview(
            HttpServletRequest req, @PathVariable String inboundNo, @RequestBody Candidate input) {
        return ApiResponse.ok(req, service.preview(sessions.principal(req), inboundNo, input));
    }

    @PostMapping("/inbounds/{inboundNo}/link")
    public ResponseEntity<ApiResponse<Receipt>> link(
            HttpServletRequest req, @PathVariable String inboundNo, @RequestBody Link input) {
        return reply(req, service.link(sessions.principal(req), inboundNo, input));
    }

    @PostMapping("/inbounds/{inboundNo}/returns")
    public ResponseEntity<ApiResponse<Receipt>> manual(
            HttpServletRequest req, @PathVariable String inboundNo, @RequestBody Start input) {
        return reply(req, service.start(sessions.principal(req), inboundNo, null, input));
    }

    @PostMapping("/inbounds/{inboundNo}/refusals/{requestNo}/returns")
    public ResponseEntity<ApiResponse<Receipt>> refusal(
            HttpServletRequest req,
            @PathVariable String inboundNo,
            @PathVariable String requestNo,
            @RequestBody Start input) {
        return reply(req, service.start(sessions.principal(req), inboundNo, requestNo, input));
    }

    @PostMapping("/returns/{returnNo}/completion")
    public ResponseEntity<ApiResponse<Receipt>> finish(
            HttpServletRequest req, @PathVariable String returnNo, @RequestBody Complete input) {
        return reply(req, service.finish(sessions.principal(req), returnNo, input));
    }

    @PostMapping("/inbounds/{inboundNo}/corrections")
    public ResponseEntity<ApiResponse<Receipt>> correct(
            HttpServletRequest req, @PathVariable String inboundNo, @RequestBody Correction input) {
        return reply(req, service.correct(sessions.principal(req), inboundNo, false, input));
    }

    @PostMapping("/returns/{returnNo}/corrections")
    public ResponseEntity<ApiResponse<Receipt>> correctReturn(
            HttpServletRequest req, @PathVariable String returnNo, @RequestBody Correction input) {
        return reply(req, service.correct(sessions.principal(req), returnNo, true, input));
    }
}
