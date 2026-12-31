package com.propertymanagement.server.web;

import com.propertymanagement.server.security.JwtAuthenticationFilter;
import com.propertymanagement.server.security.JwtClaims;
import com.propertymanagement.server.service.ApplicationService;
import com.propertymanagement.server.web.dto.ApplicationApprovalResponse;
import com.propertymanagement.server.web.dto.ApplicationResponse;
import com.propertymanagement.server.web.dto.ApproveApplicationRequest;
import com.propertymanagement.server.web.dto.CreateApplicationRequest;
import com.propertymanagement.server.web.dto.UpdateApplicationRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Application pipeline endpoints (tenant lifecycle), all protected by
 * JwtAuthenticationFilter; who may call which endpoint is enforced by the
 * @PreAuthorize role matrix below:
 *
 *   POST  /api/applications            — file for a unit (SUBMITTED).
 *                                        Admin, Manager or Applicant; an
 *                                        Applicant filing is linked to the
 *                                        caller, a Manager/Admin filing on
 *                                        behalf stays unlinked.
 *   GET   /api/applications            — newest first. Applicants see only
 *                                        their own filings; Admin, Manager
 *                                        and Viewer see every application.
 *   GET   /api/applications/{id}       — one application; an Applicant
 *                                        asking for someone else's gets
 *                                        404 (not 403), so the existence
 *                                        of other filings stays private.
 *   PATCH /api/applications/{id}       — Admin/Manager only: move to
 *                                        SCREENING/REJECTED/WITHDRAWN
 *                                        and/or update contact details
 *                                        (409 once terminal)
 *   PATCH /api/applications/{id}/approve — Admin/Manager only: the big one:
 *                                        converts the applicant to a Tenant,
 *                                        signs the lease, occupies the unit
 *                                        and raises the deposit charge,
 *                                        atomically. Optional body
 *                                        { "comment": "..." } captures the
 *                                        reviewer's approval note; a
 *                                        body-less approve stays valid.
 */
@RestController
@RequestMapping("/api/applications")
public class ApplicationController {

    private final ApplicationService applicationService;

    public ApplicationController(ApplicationService applicationService) {
        this.applicationService = applicationService;
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'APPLICANT')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApplicationResponse create(@Valid @RequestBody CreateApplicationRequest request,
                                      @RequestAttribute(JwtAuthenticationFilter.CLAIMS_ATTRIBUTE)
                                      JwtClaims claims) {
        return applicationService.create(request, claims);
    }

    @GetMapping
    public List<ApplicationResponse> findAll(
            @RequestAttribute(JwtAuthenticationFilter.CLAIMS_ATTRIBUTE) JwtClaims claims) {
        return applicationService.findAll(claims);
    }

    @GetMapping("/{id}")
    public ApplicationResponse find(@PathVariable Long id,
                                    @RequestAttribute(JwtAuthenticationFilter.CLAIMS_ATTRIBUTE)
                                    JwtClaims claims) {
        return applicationService.find(id, claims);
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @PatchMapping("/{id}")
    public ApplicationResponse update(@PathVariable Long id,
                                      @Valid @RequestBody UpdateApplicationRequest request) {
        return applicationService.update(id, request);
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @PatchMapping("/{id}/approve")
    public ApplicationApprovalResponse approve(@PathVariable Long id,
                                               @Valid @RequestBody(required = false)
                                               ApproveApplicationRequest request) {
        return applicationService.approve(id, request == null ? null : request.comment());
    }
}
