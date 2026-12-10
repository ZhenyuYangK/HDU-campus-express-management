package cn.edu.hdu.express.controller;

import cn.edu.hdu.express.common.response.ApiResponse;
import cn.edu.hdu.express.common.validation.Inputs;
import cn.edu.hdu.express.config.Access;
import cn.edu.hdu.express.dto.response.ReferenceResponses.Company;
import cn.edu.hdu.express.dto.response.ReferenceResponses.DeleteConfirmation;
import cn.edu.hdu.express.dto.response.ReferenceResponses.Items;
import cn.edu.hdu.express.entity.Role;
import cn.edu.hdu.express.service.CompanyDeletionConfirmations;
import cn.edu.hdu.express.service.ReferenceService;
import cn.edu.hdu.express.service.SessionAccess;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@Access(roles = Role.admin)
public class ReferenceController {
    public record CompanyInput(String companyName) {}

    private final ReferenceService references;
    private final SessionAccess sessions;
    private final CompanyDeletionConfirmations confirmations;

    public ReferenceController(ReferenceService references, SessionAccess sessions,
                               CompanyDeletionConfirmations confirmations) {
        this.references = references;
        this.sessions = sessions;
        this.confirmations = confirmations;
    }

    @GetMapping("/courier-companies")
    public ApiResponse<Items<Company>> companies(HttpServletRequest request) {
        return ApiResponse.ok(request, new Items<>(references.companies()));
    }

    @PostMapping(path = "/courier-companies", consumes = "application/json")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Company> create(HttpServletRequest request, @RequestBody CompanyInput input) {
        return ApiResponse.ok(request, references.create(sessions.principal(request), input.companyName()));
    }

    @PutMapping(path = "/courier-companies/{companyId}", consumes = "application/json")
    public ApiResponse<Company> rename(HttpServletRequest request, @PathVariable String companyId,
                                       @RequestBody CompanyInput input) {
        return ApiResponse.ok(request, references.rename(sessions.principal(request), Inputs.id(companyId, "companyId"),
                input.companyName()));
    }

    @PostMapping("/courier-companies/{companyId}/deletion-check")
    public ApiResponse<DeleteConfirmation> checkDeletion(HttpServletRequest request, @PathVariable String companyId) {
        String confirmation = confirmations.issue(request.getSession(false), Inputs.id(companyId, "companyId"));
        return ApiResponse.ok(request, new DeleteConfirmation(confirmation));
    }

    @DeleteMapping("/courier-companies/{companyId}")
    public ApiResponse<Void> delete(HttpServletRequest request, @PathVariable String companyId,
                                    @RequestHeader(name = "X-Delete-Confirmation", required = false) String token) {
        confirmations.delete(request.getSession(false), sessions.principal(request),
                Inputs.id(companyId, "companyId"), token);
        return ApiResponse.ok(request, null);
    }

    @GetMapping("/storage-locations")
    public ApiResponse<Items<String>> locations(HttpServletRequest request) {
        return ApiResponse.ok(request, new Items<>(references.locations()));
    }
}
