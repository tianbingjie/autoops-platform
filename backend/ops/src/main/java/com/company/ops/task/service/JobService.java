package com.company.ops.task.service;

import com.company.ops.asset.entity.Asset;
import com.company.ops.asset.entity.AssetEnvironment;
import com.company.ops.asset.entity.AssetStatus;
import com.company.ops.asset.repository.AssetRepository;
import com.company.ops.asset.service.SshCommandPolicy;
import com.company.ops.audit.service.AuditService;
import com.company.ops.common.exception.ApiException;
import com.company.ops.task.dto.CreateJobRequest;
import com.company.ops.task.dto.CreateTemplateRequest;
import com.company.ops.task.dto.HostResultResponse;
import com.company.ops.task.dto.JobResponse;
import com.company.ops.task.dto.JobTargetResponse;
import com.company.ops.task.dto.TemplateResponse;
import com.company.ops.task.entity.AutomationJob;
import com.company.ops.task.entity.JobStatus;
import com.company.ops.task.entity.JobTarget;
import com.company.ops.task.entity.JobTemplate;
import com.company.ops.task.entity.RiskLevel;
import com.company.ops.task.repository.AutomationJobRepository;
import com.company.ops.task.repository.JobHostResultRepository;
import com.company.ops.task.repository.JobTargetRepository;
import com.company.ops.task.repository.JobTemplateRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import com.company.ops.user.service.ResourceScopeService;
import com.company.ops.notification.NotificationService;
import com.company.ops.monitoring.MaintenanceWindowService;

@Service
public class JobService {
    private final JobTemplateRepository templateRepository;
    private final AutomationJobRepository jobRepository;
    private final JobTargetRepository targetRepository;
    private final JobHostResultRepository hostResultRepository;
    private final AssetRepository assetRepository;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;
    private final ResourceScopeService resourceScopeService;
    private final NotificationService notificationService;
    private final MaintenanceWindowService maintenanceWindowService;
    private final SshCommandPolicy sshCommandPolicy;

    public JobService(JobTemplateRepository templateRepository, AutomationJobRepository jobRepository,
                      JobTargetRepository targetRepository, JobHostResultRepository hostResultRepository,
                      AssetRepository assetRepository, AuditService auditService, ObjectMapper objectMapper,
                      ResourceScopeService resourceScopeService, NotificationService notificationService,
                      MaintenanceWindowService maintenanceWindowService, SshCommandPolicy sshCommandPolicy) {
        this.templateRepository = templateRepository;
        this.jobRepository = jobRepository;
        this.targetRepository = targetRepository;
        this.hostResultRepository = hostResultRepository;
        this.assetRepository = assetRepository;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
        this.resourceScopeService = resourceScopeService;
        this.notificationService = notificationService;
        this.maintenanceWindowService = maintenanceWindowService;
        this.sshCommandPolicy = sshCommandPolicy;
    }

    @Transactional
    public TemplateResponse createTemplate(CreateTemplateRequest request, String actor, String sourceIp) {
        String name = request.name().trim();
        if (templateRepository.existsByName(name)) {
            throw new ApiException(HttpStatus.CONFLICT, "模板名称已存在");
        }
        String path = request.playbookPath().trim();
        if (path.startsWith("/") || path.contains("..")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Playbook 路径必须是安全的相对路径");
        }
        Set<String> allowed = request.allowedParameters() == null ? Set.of() : new TreeSet<>(request.allowedParameters());
        JobTemplate template = templateRepository.save(new JobTemplate(name, request.description().trim(), path,
                request.gitRevision().trim(), request.riskLevel(), request.requiresApproval(),
                String.join(",", allowed), actor));
        auditService.record(actor, sourceIp, "TEMPLATE_CREATE", "JOB_TEMPLATE", template.getId().toString(),
                "SUCCESS", "name=" + template.getName() + ", revision=" + template.getGitRevision());
        return TemplateResponse.from(template);
    }

    @Transactional(readOnly = true)
    public Page<TemplateResponse> listTemplates(Pageable pageable) {
        return templateRepository.findAll(pageable).map(TemplateResponse::from);
    }

    @Transactional(readOnly = true)
    public TemplateResponse getTemplate(Long id) {
        return TemplateResponse.from(requireTemplate(id));
    }

    @Transactional
    public TemplateResponse setTemplateEnabled(Long id, boolean enabled, long version, String actor, String sourceIp) {
        JobTemplate template = requireTemplate(id);
        if (template.getVersion() != version) {
            throw new ApiException(HttpStatus.CONFLICT, "模板已被其他用户修改，请刷新后重试");
        }
        template.setEnabled(enabled);
        auditService.record(actor, sourceIp, "TEMPLATE_STATUS_CHANGE", "JOB_TEMPLATE", id.toString(),
                "SUCCESS", "enabled=" + enabled);
        return TemplateResponse.from(template);
    }

    @Transactional
    public JobResponse createJob(CreateJobRequest request, String actor, String sourceIp, boolean unrestricted) {
        AutomationJob existing = jobRepository.findByRequestKey(request.requestKey()).orElse(null);
        if (existing != null) {
            return toResponse(existing, true);
        }
        JobTemplate template = requireTemplate(request.templateId());
        if (!template.isEnabled()) {
            throw new ApiException(HttpStatus.CONFLICT, "任务模板已停用");
        }
        Set<Long> uniqueIds = new LinkedHashSet<>(request.assetIds());
        List<Asset> assets = assetRepository.findAllById(uniqueIds);
        if (assets.size() != uniqueIds.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "部分目标资产不存在");
        }
        if (assets.stream().anyMatch(asset -> asset.getStatus() == AssetStatus.RETIRED)) {
            throw new ApiException(HttpStatus.CONFLICT, "退役资产不能作为任务目标");
        }
        resourceScopeService.assertAllowed(actor,unrestricted,assets);
        maintenanceWindowService.assertAssetsAvailable(assets);
        Map<String, String> parameters = normalizeAndValidateParameters(template, request.parameters());
        boolean production = assets.stream().anyMatch(asset -> asset.getEnvironment() == AssetEnvironment.PRODUCTION);
        boolean approvalRequired = template.isRequiresApproval() || production
                || template.getRiskLevel() == RiskLevel.HIGH || template.getRiskLevel() == RiskLevel.CRITICAL;
        AutomationJob job = jobRepository.save(new AutomationJob(request.requestKey(), template, actor,
                request.reason().trim(), blankToNull(request.ticketNo()), writeParameters(parameters), approvalRequired));
        List<JobTarget> targets = assets.stream().map(asset -> new JobTarget(job, asset.getId(), asset.getAssetCode(),
                asset.getHostname(), asset.getManagementIp(), asset.getSshPort())).toList();
        targetRepository.saveAll(targets);
        auditService.record(actor, sourceIp, "JOB_CREATE", "JOB", job.getId().toString(), "SUCCESS",
                "template=" + template.getName() + ", targets=" + targets.size() + ", approvalRequired=" + approvalRequired);
        if(approvalRequired)notificationService.send("JOB_PENDING_APPROVAL",job.getId(),job.getStatus().name(),
                "任务 "+job.getId()+" 等待审批");
        return toResponse(job, true);
    }

    @Transactional
    public JobResponse approve(Long id, boolean approved, String comment, String actor, String sourceIp) {
        AutomationJob job = lockedJob(id);
        if (job.getStatus() != JobStatus.PENDING_APPROVAL) {
            throw new ApiException(HttpStatus.CONFLICT, "当前任务状态不能审批");
        }
        if (job.getApplicant().equals(actor)) {
            throw new ApiException(HttpStatus.CONFLICT, "申请人不能审批自己的任务");
        }
        if (approved) job.approve(actor, blankToNull(comment)); else job.reject(actor, blankToNull(comment));
        auditService.record(actor, sourceIp, approved ? "JOB_APPROVE" : "JOB_REJECT", "JOB", id.toString(),
                "SUCCESS", "comment=" + safeAuditText(comment));
        return toResponse(job, true);
    }

    @Transactional
    public JobResponse queue(Long id, String actor, String sourceIp) {
        AutomationJob job = lockedJob(id);
        if (job.getStatus() != JobStatus.APPROVED) {
            throw new ApiException(HttpStatus.CONFLICT, "只有已批准任务可以进入执行队列");
        }
        job.queue();
        auditService.record(actor, sourceIp, "JOB_QUEUE", "JOB", id.toString(), "SUCCESS", null);
        return toResponse(job, true);
    }

    @Transactional
    public JobResponse cancel(Long id, String actor, String sourceIp) {
        AutomationJob job = lockedJob(id);
        if (job.getStatus().isTerminal()) {
            throw new ApiException(HttpStatus.CONFLICT, "已结束任务不能取消");
        }
        job.requestCancel();
        auditService.record(actor, sourceIp, "JOB_CANCEL", "JOB", id.toString(), "SUCCESS", null);
        return toResponse(job, true);
    }

    @Transactional(readOnly = true)
    public Page<JobResponse> listJobs(JobStatus status, String applicant, Pageable pageable) {
        return jobRepository.search(status, blankToNull(applicant), pageable).map(job -> toResponse(job, false));
    }

    @Transactional(readOnly = true)
    public JobResponse getJob(Long id) {
        return toResponse(requireJob(id), true);
    }

    private Map<String, String> normalizeAndValidateParameters(JobTemplate template, Map<String, String> supplied) {
        Map<String, String> parameters = supplied == null ? Map.of() : new LinkedHashMap<>(supplied);
        Set<String> allowed = template.getAllowedParameters().isBlank() ? Set.of()
                : Set.of(template.getAllowedParameters().split(","));
        if (!allowed.containsAll(parameters.keySet())) {
            Set<String> rejected = new TreeSet<>(parameters.keySet());
            rejected.removeAll(allowed);
            throw new ApiException(HttpStatus.BAD_REQUEST, "模板不允许参数: " + rejected);
        }
        parameters.replaceAll((key, value) -> value == null ? "" : value.trim());
        if ("builtin/quick_command.yml".equals(template.getPlaybookPath())) {
            if (!parameters.keySet().equals(Set.of("command", "working_directory", "timeout_seconds"))) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "快捷命令参数不完整");
            }
            parameters.put("command", sshCommandPolicy.resolve(parameters.get("command")).remoteCommand());
            String directory = parameters.get("working_directory");
            if (!directory.startsWith("/") || directory.contains("..") || directory.contains("\n") || directory.contains("\r")) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "快捷命令运行路径不合法");
            }
            if (!Set.of("10", "30", "60").contains(parameters.get("timeout_seconds"))) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "快捷命令超时只能是 10、30 或 60 秒");
            }
        }
        return parameters;
    }

    private JobResponse toResponse(AutomationJob job, boolean includeDetails) {
        List<JobTargetResponse> targets = includeDetails ? targetRepository.findByJobIdOrderByAssetCode(job.getId())
                .stream().map(JobTargetResponse::from).toList() : List.of();
        List<HostResultResponse> results = includeDetails ? hostResultRepository.findByJobIdOrderByAssetCode(job.getId())
                .stream().map(HostResultResponse::from).toList() : List.of();
        return new JobResponse(job.getId(), job.getRequestKey(), job.getTemplate().getId(), job.getTemplate().getName(),
                job.getTemplate().getGitRevision(), job.getTemplate().getRiskLevel(), job.getApplicant(), job.getReason(),
                job.getTicketNo(), readParameters(job.getParametersJson()), job.getStatus(), job.isApprovalRequired(),
                job.getApprovedBy(), job.getApprovalComment(), job.getApprovedAt(),
                job.getRunner() == null ? null : job.getRunner().getName(), job.getLeaseExpiresAt(), job.getStartedAt(),
                job.getFinishedAt(), job.getExitCode(), job.getOutputExcerpt(), job.getVersion(), job.getCreatedAt(),
                job.getMaxConcurrency(), job.getBatchSize(), job.getFailurePolicy(), job.getRetryCount(),
                job.getSourceScheduleId(), targets, results);
    }

    @Transactional
    public void configureExecutionPolicy(Long jobId, int maxConcurrency, int batchSize,
                                         String failurePolicy, int retryCount, Long sourceScheduleId) {
        lockedJob(jobId).configureExecutionPolicy(maxConcurrency, batchSize, failurePolicy, retryCount, sourceScheduleId);
    }

    private JobTemplate requireTemplate(Long id) {
        return templateRepository.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "任务模板不存在"));
    }
    private AutomationJob requireJob(Long id) {
        return jobRepository.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "任务不存在"));
    }
    private AutomationJob lockedJob(Long id) {
        return jobRepository.findLockedById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "任务不存在"));
    }
    private String writeParameters(Map<String, String> parameters) {
        try { return objectMapper.writeValueAsString(parameters); }
        catch (Exception exception) { throw new IllegalStateException("任务参数序列化失败", exception); }
    }
    private Map<String, String> readParameters(String json) {
        try { return objectMapper.readValue(json, new TypeReference<>() {}); }
        catch (Exception exception) { throw new IllegalStateException("任务参数读取失败", exception); }
    }
    private String blankToNull(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    private String safeAuditText(String value) { return value == null ? null : value.replaceAll("[\\r\\n]", " "); }
}
