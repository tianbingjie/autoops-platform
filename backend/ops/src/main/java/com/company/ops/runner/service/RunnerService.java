package com.company.ops.runner.service;

import com.company.ops.audit.service.AuditService;
import com.company.ops.common.exception.ApiException;
import com.company.ops.runner.dto.CreateRunnerRequest;
import com.company.ops.runner.dto.RunnerCreatedResponse;
import com.company.ops.runner.dto.RunnerHostResultRequest;
import com.company.ops.runner.dto.RunnerReportRequest;
import com.company.ops.runner.dto.RunnerResponse;
import com.company.ops.runner.dto.RunnerTaskResponse;
import com.company.ops.runner.entity.Runner;
import com.company.ops.runner.entity.RunnerStatus;
import com.company.ops.runner.repository.RunnerRepository;
import com.company.ops.task.dto.JobTargetResponse;
import com.company.ops.task.entity.AutomationJob;
import com.company.ops.task.entity.JobHostResult;
import com.company.ops.task.entity.JobStatus;
import com.company.ops.task.entity.JobTarget;
import com.company.ops.task.repository.AutomationJobRepository;
import com.company.ops.task.repository.JobHostResultRepository;
import com.company.ops.task.repository.JobTargetRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import com.company.ops.notification.NotificationService;

@Service
public class RunnerService {
    private final RunnerRepository runnerRepository;
    private final AutomationJobRepository jobRepository;
    private final JobTargetRepository targetRepository;
    private final JobHostResultRepository resultRepository;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;
    private final long leaseSeconds;
    private final NotificationService notificationService;
    private final SecureRandom secureRandom = new SecureRandom();

    public RunnerService(RunnerRepository runnerRepository, AutomationJobRepository jobRepository,
                         JobTargetRepository targetRepository, JobHostResultRepository resultRepository,
                         AuditService auditService, ObjectMapper objectMapper,
                         NotificationService notificationService,
                         @Value("${app.runner.lease-seconds:300}") long leaseSeconds) {
        this.runnerRepository = runnerRepository; this.jobRepository = jobRepository;
        this.targetRepository = targetRepository; this.resultRepository = resultRepository;
        this.auditService = auditService; this.objectMapper = objectMapper; this.leaseSeconds = leaseSeconds;
        this.notificationService=notificationService;
    }

    @Transactional
    public RunnerCreatedResponse create(CreateRunnerRequest request, String actor, String sourceIp) {
        if (runnerRepository.existsByName(request.name().trim())) {
            throw new ApiException(HttpStatus.CONFLICT, "Runner 名称已存在");
        }
        String token = randomToken();
        Runner runner = runnerRepository.save(new Runner(request.name().trim(), request.poolName().trim(), hash(token)));
        auditService.record(actor, sourceIp, "RUNNER_CREATE", "RUNNER", runner.getId().toString(), "SUCCESS",
                "name=" + runner.getName() + ", pool=" + runner.getPoolName());
        return new RunnerCreatedResponse(runner.getId(), runner.getName(), runner.getPoolName(), token);
    }

    @Transactional(readOnly = true)
    public List<RunnerResponse> list() {
        return runnerRepository.findAll(Sort.by("name")).stream().map(RunnerResponse::from).toList();
    }

    @Transactional
    public RunnerTaskResponse poll(Long runnerId, String token) {
        Runner runner = authenticate(runnerId, token);
        runner.heartbeat();
        List<AutomationJob> queued = jobRepository.findQueuedForUpdate(PageRequest.of(0, 1));
        if (queued.isEmpty()) {
            return null;
        }
        AutomationJob job = queued.get(0);
        String leaseToken = randomToken();
        Instant expiresAt = Instant.now().plusSeconds(leaseSeconds);
        job.lease(runner, hash(leaseToken), expiresAt);
        List<JobTargetResponse> targets = targetRepository.findByJobIdOrderByAssetCode(job.getId()).stream()
                .map(JobTargetResponse::from).toList();
        return new RunnerTaskResponse(job.getId(), leaseToken, expiresAt, job.getTemplate().getPlaybookPath(),
                job.getTemplate().getGitRevision(), readParameters(job.getParametersJson()), job.getMaxConcurrency(),
                job.getBatchSize(), job.getFailurePolicy(), job.getRetryCount(), targets);
    }

    @Transactional
    public boolean control(Long jobId, Long runnerId, String token, String leaseToken) {
        Runner runner = authenticate(runnerId, token);
        runner.heartbeat();
        AutomationJob job = lockedJob(jobId);
        verifyLease(job, runner, leaseToken);
        job.renewLease(Instant.now().plusSeconds(leaseSeconds));
        return job.getStatus() == JobStatus.CANCEL_REQUESTED;
    }

    @Transactional
    public void report(Long jobId, Long runnerId, String token, String leaseToken, RunnerReportRequest request) {
        Runner runner = authenticate(runnerId, token);
        runner.heartbeat();
        AutomationJob job = lockedJob(jobId);
        verifyLease(job, runner, leaseToken);
        if (job.getStatus() != JobStatus.RUNNING && job.getStatus() != JobStatus.CANCEL_REQUESTED) {
            throw new ApiException(HttpStatus.CONFLICT, "任务当前状态不能上报结果");
        }
        List<JobTarget> targets = targetRepository.findByJobIdOrderByAssetCode(jobId);
        Set<String> targetCodes = targets.stream().map(JobTarget::getAssetCode)
                .collect(java.util.stream.Collectors.toCollection(HashSet::new));
        List<RunnerHostResultRequest> hostResults = request.hostResults() == null ? List.of() : request.hostResults();
        if (hostResults.stream().anyMatch(result -> !targetCodes.contains(result.assetCode()))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "上报结果包含非任务目标资产");
        }
        Set<String> reportedCodes = hostResults.stream().map(RunnerHostResultRequest::assetCode)
                .collect(java.util.stream.Collectors.toSet());
        if (reportedCodes.size() != hostResults.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "同一目标资产不能重复上报结果");
        }
        if (!reportedCodes.equals(targetCodes)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "必须上报全部任务目标资产的结果");
        }
        resultRepository.deleteByJobId(jobId);
        resultRepository.saveAll(hostResults.stream().map(result -> new JobHostResult(job, result.assetCode(),
                result.status(), result.changed(), result.summary())).toList());
        String output = truncate(request.outputExcerpt(), 4000);
        if (request.canceled() || job.getStatus() == JobStatus.CANCEL_REQUESTED) {
            job.canceled(output);
        } else {
            long succeededTargets = hostResults.stream()
                    .filter(result -> result.status() == com.company.ops.task.entity.HostResultStatus.SUCCEEDED).count();
            JobStatus finalStatus = succeededTargets == hostResults.size() ? JobStatus.SUCCEEDED
                    : succeededTargets > 0 ? JobStatus.PARTIAL : JobStatus.FAILED;
            job.finish(finalStatus, request.exitCode(), output);
        }
        auditService.record("runner:" + runner.getName(), "internal", "JOB_REPORT", "JOB", jobId.toString(),
                "SUCCESS", "status=" + job.getStatus() + ", exitCode=" + request.exitCode());
        if(job.getStatus()==JobStatus.FAILED||job.getStatus()==JobStatus.PARTIAL||job.getStatus()==JobStatus.CANCELED)
            notificationService.send("JOB_FINISHED",jobId,job.getStatus().name(),"任务 "+jobId+" 执行结束");
    }

    @Scheduled(fixedDelayString = "${app.runner.timeout-scan-millis:30000}")
    @Transactional
    public void expireLeases() {
        List<AutomationJob> expired = jobRepository.findByStatusInAndLeaseExpiresAtBefore(
                List.of(JobStatus.RUNNING, JobStatus.CANCEL_REQUESTED), Instant.now());
        expired.forEach(AutomationJob::timedOut);
    }

    private Runner authenticate(Long runnerId, String token) {
        Runner runner = runnerRepository.findById(runnerId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Runner 认证失败"));
        if (runner.getStatus() != RunnerStatus.ACTIVE
                || !MessageDigest.isEqual(runner.getTokenHash().getBytes(StandardCharsets.UTF_8),
                hash(token).getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Runner 认证失败");
        }
        return runner;
    }

    private void verifyLease(AutomationJob job, Runner runner, String leaseToken) {
        if (job.getRunner() == null || !job.getRunner().getId().equals(runner.getId())
                || job.getLeaseTokenHash() == null
                || !MessageDigest.isEqual(job.getLeaseTokenHash().getBytes(StandardCharsets.UTF_8),
                hash(leaseToken).getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "任务租约无效");
        }
    }
    private AutomationJob lockedJob(Long id) {
        return jobRepository.findLockedById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "任务不存在"));
    }
    private String randomToken() { byte[] value = new byte[32]; secureRandom.nextBytes(value); return Base64.getUrlEncoder().withoutPadding().encodeToString(value); }
    private String hash(String value) {
        try { return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception exception) { throw new IllegalStateException("令牌摘要失败", exception); }
    }
    private Map<String, String> readParameters(String json) {
        try { return objectMapper.readValue(json, new TypeReference<>() {}); }
        catch (Exception exception) { throw new IllegalStateException("任务参数读取失败", exception); }
    }
    private String truncate(String value, int max) { return value == null || value.length() <= max ? value : value.substring(0, max); }
}
