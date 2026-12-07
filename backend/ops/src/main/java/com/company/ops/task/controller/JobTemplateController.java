package com.company.ops.task.controller;

import com.company.ops.task.dto.CreateTemplateRequest;
import com.company.ops.task.dto.TemplateResponse;
import com.company.ops.task.dto.TemplateStatusRequest;
import com.company.ops.task.service.JobService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import com.company.ops.common.dto.PageResponse;

@RestController
@RequestMapping("/api/job-templates")
public class JobTemplateController {
    private final JobService jobService;
    public JobTemplateController(JobService jobService) { this.jobService = jobService; }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TemplateResponse create(@Valid @RequestBody CreateTemplateRequest request, Authentication authentication,
                                   HttpServletRequest servletRequest) {
        return jobService.createTemplate(request, authentication.getName(), servletRequest.getRemoteAddr());
    }
    @GetMapping public PageResponse<TemplateResponse> list(Pageable pageable) { return PageResponse.from(jobService.listTemplates(pageable)); }
    @GetMapping("/{id}") public TemplateResponse get(@PathVariable Long id) { return jobService.getTemplate(id); }
    @PatchMapping("/{id}/status")
    public TemplateResponse setEnabled(@PathVariable Long id, @Valid @RequestBody TemplateStatusRequest request,
                                       Authentication authentication, HttpServletRequest servletRequest) {
        return jobService.setTemplateEnabled(id, request.enabled(), request.version(), authentication.getName(),
                servletRequest.getRemoteAddr());
    }
}
