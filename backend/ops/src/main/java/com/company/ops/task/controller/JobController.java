package com.company.ops.task.controller;

import com.company.ops.task.dto.ApprovalRequest;
import com.company.ops.task.dto.CreateJobRequest;
import com.company.ops.task.dto.JobResponse;
import com.company.ops.task.entity.JobStatus;
import com.company.ops.task.service.JobService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import com.company.ops.common.dto.PageResponse;

@RestController
@RequestMapping("/api/jobs")
public class JobController {
    private final JobService jobService;
    public JobController(JobService jobService) { this.jobService = jobService; }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public JobResponse create(@Valid @RequestBody CreateJobRequest request, Authentication authentication,
                              HttpServletRequest servletRequest) {
        boolean unrestricted=authentication.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("asset:all"));
        return jobService.createJob(request, authentication.getName(), servletRequest.getRemoteAddr(),unrestricted);
    }
    @GetMapping
    public PageResponse<JobResponse> list(@RequestParam(required = false) JobStatus status,
                                  @RequestParam(required = false) String applicant, Pageable pageable) {
        return PageResponse.from(jobService.listJobs(status, applicant, pageable));
    }
    @GetMapping("/{id}") public JobResponse get(@PathVariable Long id) { return jobService.getJob(id); }
    @PostMapping("/{id}/approve")
    public JobResponse approve(@PathVariable Long id, @Valid @RequestBody ApprovalRequest request,
                               Authentication authentication, HttpServletRequest servletRequest) {
        return jobService.approve(id, true, request.comment(), authentication.getName(), servletRequest.getRemoteAddr());
    }
    @PostMapping("/{id}/reject")
    public JobResponse reject(@PathVariable Long id, @Valid @RequestBody ApprovalRequest request,
                              Authentication authentication, HttpServletRequest servletRequest) {
        return jobService.approve(id, false, request.comment(), authentication.getName(), servletRequest.getRemoteAddr());
    }
    @PostMapping("/{id}/queue")
    public JobResponse queue(@PathVariable Long id, Authentication authentication, HttpServletRequest servletRequest) {
        return jobService.queue(id, authentication.getName(), servletRequest.getRemoteAddr());
    }
    @PostMapping("/{id}/cancel")
    public JobResponse cancel(@PathVariable Long id, Authentication authentication, HttpServletRequest servletRequest) {
        return jobService.cancel(id, authentication.getName(), servletRequest.getRemoteAddr());
    }
}
