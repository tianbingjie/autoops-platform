package com.company.ops.runner.controller;

import com.company.ops.runner.dto.RunnerControlResponse;
import com.company.ops.runner.dto.RunnerReportRequest;
import com.company.ops.runner.dto.RunnerTaskResponse;
import com.company.ops.runner.service.RunnerService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/runner-work")
public class RunnerWorkController {
    private final RunnerService runnerService;
    public RunnerWorkController(RunnerService runnerService) { this.runnerService = runnerService; }

    @PostMapping("/poll")
    public ResponseEntity<RunnerTaskResponse> poll(@RequestHeader("X-Runner-Id") Long runnerId,
                                                   @RequestHeader("X-Runner-Token") String token) {
        RunnerTaskResponse task = runnerService.poll(runnerId, token);
        return task == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(task);
    }

    @GetMapping("/jobs/{jobId}/control")
    public RunnerControlResponse control(@PathVariable Long jobId,
                                         @RequestHeader("X-Runner-Id") Long runnerId,
                                         @RequestHeader("X-Runner-Token") String token,
                                         @RequestHeader("X-Lease-Token") String leaseToken) {
        return new RunnerControlResponse(runnerService.control(jobId, runnerId, token, leaseToken));
    }

    @PostMapping("/jobs/{jobId}/report")
    public ResponseEntity<Void> report(@PathVariable Long jobId,
                                       @RequestHeader("X-Runner-Id") Long runnerId,
                                       @RequestHeader("X-Runner-Token") String token,
                                       @RequestHeader("X-Lease-Token") String leaseToken,
                                       @Valid @RequestBody RunnerReportRequest request) {
        runnerService.report(jobId, runnerId, token, leaseToken, request);
        return ResponseEntity.noContent().build();
    }
}
