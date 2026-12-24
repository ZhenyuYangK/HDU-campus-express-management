package cn.edu.hdu.express.controller;

import cn.edu.hdu.express.common.response.ApiResponse;
import cn.edu.hdu.express.config.Access;
import cn.edu.hdu.express.dto.request.StudentRequests.*;
import cn.edu.hdu.express.dto.response.StudentParcel;
import cn.edu.hdu.express.entity.Role;
import cn.edu.hdu.express.service.SessionAccess;
import cn.edu.hdu.express.service.StudentService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/student")
@Access(roles = Role.student)
public class StudentController {
    private final StudentService service;
    private final SessionAccess sessions;

    public StudentController(StudentService service, SessionAccess sessions) {
        this.service = service;
        this.sessions = sessions;
    }

    @PostMapping("/pickups")
    public ApiResponse<StudentParcel> direct(HttpServletRequest req, @RequestBody DirectPickup body) {
        return ApiResponse.ok(req, service.direct(sessions.principal(req), body));
    }

    @GetMapping("/parcels")
    public ApiResponse<StudentParcel.Page> list(HttpServletRequest req, @RequestParam(required=false) String status,
            @RequestParam(defaultValue="1") int page, @RequestParam(defaultValue="20") int size) {
        return ApiResponse.ok(req, service.list(sessions.principal(req), status, page, size));
    }

    @GetMapping("/parcels/{no}")
    public ApiResponse<StudentParcel> detail(HttpServletRequest req, @PathVariable String no) {
        return ApiResponse.ok(req, service.detail(sessions.principal(req), no));
    }

    @PostMapping("/parcels/{no}/pickup")
    public ApiResponse<StudentParcel> pickup(HttpServletRequest req, @PathVariable String no,
                                            @RequestBody Pickup body) {
        return ApiResponse.ok(req, service.pickup(sessions.principal(req), no, body));
    }

    @PostMapping("/parcels/{no}/refusals")
    public ApiResponse<StudentParcel> refuse(HttpServletRequest req, @PathVariable String no,
                                            @RequestBody Refuse body) {
        return ApiResponse.ok(req, service.refuse(sessions.principal(req), no, body));
    }

    @PostMapping("/parcels/{no}/refusals/{requestNo}/withdraw")
    public ApiResponse<StudentParcel> withdraw(HttpServletRequest req, @PathVariable String no,
            @PathVariable String requestNo, @RequestBody Withdraw body) {
        return ApiResponse.ok(req, service.withdraw(sessions.principal(req), no, requestNo, body));
    }
}
