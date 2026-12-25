package cn.edu.hdu.express.controller;

import cn.edu.hdu.express.common.response.ApiResponse;
import cn.edu.hdu.express.config.Access;
import cn.edu.hdu.express.dto.request.ShipmentRequests.*;
import cn.edu.hdu.express.dto.response.ShipmentResponses.*;
import cn.edu.hdu.express.entity.Role;
import cn.edu.hdu.express.service.SessionAccess;
import cn.edu.hdu.express.service.ShipmentService;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/shipments")
public class ShipmentController {
    private final ShipmentService service;
    private final SessionAccess sessions;

    public ShipmentController(ShipmentService service, SessionAccess sessions) {
        this.service = service;
        this.sessions = sessions;
    }

    @GetMapping("/options")
    @Access(roles = Role.staff)
    public ApiResponse<Options> options(HttpServletRequest req) {
        return ApiResponse.ok(req, service.options(sessions.principal(req)));
    }

    @GetMapping
    @Access(roles = {Role.student, Role.staff, Role.admin})
    public ApiResponse<Page> list(HttpServletRequest req, @ModelAttribute Filters filters) {
        return ApiResponse.ok(req, service.list(sessions.principal(req), filters));
    }

    @PostMapping
    @Access(roles = Role.student)
    public ResponseEntity<ApiResponse<Detail>> submit(
            HttpServletRequest req, @RequestBody Submit input) {
        SubmitResult result = service.submit(sessions.principal(req), input);
        return ResponseEntity.status(result.created() ? 201 : 200)
                .body(ApiResponse.ok(req, result.detail()));
    }

    @GetMapping("/{applicationNo}")
    @Access(roles = {Role.student, Role.staff, Role.admin})
    public ApiResponse<Detail> detail(
            HttpServletRequest req, @PathVariable String applicationNo) {
        return ApiResponse.ok(req, service.detail(sessions.principal(req), applicationNo));
    }

    @PostMapping("/{applicationNo}/acceptance")
    @Access(roles = Role.staff)
    public ApiResponse<Detail> accept(
            HttpServletRequest req,
            @PathVariable String applicationNo,
            @RequestBody Accept input) {
        return ApiResponse.ok(req, service.accept(sessions.principal(req), applicationNo, input));
    }

    @PostMapping("/{applicationNo}/dispatch")
    @Access(roles = Role.staff)
    public ApiResponse<Detail> dispatch(
            HttpServletRequest req,
            @PathVariable String applicationNo,
            @RequestBody Dispatch input) {
        return ApiResponse.ok(req, service.dispatch(sessions.principal(req), applicationNo, input));
    }

    @PostMapping("/{applicationNo}/cancellation")
    @Access(roles = {Role.student, Role.staff})
    public ApiResponse<Detail> cancel(
            HttpServletRequest req,
            @PathVariable String applicationNo,
            @RequestBody(required = false) Cancel input) {
        return ApiResponse.ok(req, service.cancel(sessions.principal(req), applicationNo, input));
    }

    @PostMapping("/{applicationNo}/corrections")
    @Access(roles = Role.staff)
    public ResponseEntity<ApiResponse<Detail>> correct(
            HttpServletRequest req,
            @PathVariable String applicationNo,
            @RequestBody Correction input) {
        return ResponseEntity.status(201)
                .body(
                        ApiResponse.ok(
                                req, service.correct(sessions.principal(req), applicationNo, input)));
    }
}
