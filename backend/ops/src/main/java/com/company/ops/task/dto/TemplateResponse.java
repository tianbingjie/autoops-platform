package com.company.ops.task.dto;

import com.company.ops.task.entity.JobTemplate;
import com.company.ops.task.entity.RiskLevel;
import java.time.Instant;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;

public record TemplateResponse(Long id, String name, String description, String playbookPath,
                               String gitRevision, RiskLevel riskLevel, boolean requiresApproval,
                               Set<String> allowedParameters, boolean enabled, String createdBy,
                               long version, Instant createdAt, Instant updatedAt) {
    public static TemplateResponse from(JobTemplate template) {
        Set<String> parameters = template.getAllowedParameters().isBlank() ? Set.of()
                : new TreeSet<>(Arrays.asList(template.getAllowedParameters().split(",")));
        return new TemplateResponse(template.getId(), template.getName(), template.getDescription(),
                template.getPlaybookPath(), template.getGitRevision(), template.getRiskLevel(),
                template.isRequiresApproval(), parameters, template.isEnabled(), template.getCreatedBy(),
                template.getVersion(), template.getCreatedAt(), template.getUpdatedAt());
    }
}
