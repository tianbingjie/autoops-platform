package com.company.ops.runner.controller;

import com.company.ops.runner.dto.CreateRunnerRequest;
import com.company.ops.runner.dto.RunnerCreatedResponse;
import com.company.ops.runner.dto.RunnerResponse;
import com.company.ops.runner.service.RunnerService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/runners")
public class RunnerAdminController {
    private final RunnerService runnerService;
    public RunnerAdminController(RunnerService runnerService) { this.runnerService = runnerService; }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RunnerCreatedResponse create(@Valid @RequestBody CreateRunnerRequest request,
                                        Authentication authentication, HttpServletRequest servletRequest) {
        return runnerService.create(request, authentication.getName(), servletRequest.getRemoteAddr());
    }
    @GetMapping public List<RunnerResponse> list() { return runnerService.list(); }
}
