package com.company.ops.audit.controller;

import com.company.ops.audit.dto.AuditLogResponse;
import com.company.ops.audit.repository.AuditLogRepository;
import com.company.ops.audit.entity.AuditLog;
import com.company.ops.audit.service.AuditService;
import com.company.ops.common.exception.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.company.ops.common.dto.PageResponse;

@RestController
@RequestMapping("/api/audit-logs")
public class AuditController {
    private final AuditLogRepository auditLogRepository;
    private final AuditService auditService;

    public AuditController(AuditLogRepository auditLogRepository, AuditService auditService) {
        this.auditLogRepository = auditLogRepository;
        this.auditService = auditService;
    }

    @GetMapping
    public PageResponse<AuditLogResponse> list(@RequestParam(required = false) String actor,
                                       @RequestParam(required = false) String action,
                                       @RequestParam(required = false) String resourceType,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
                                       Pageable pageable) {
        validateRange(from, to);
        return PageResponse.from(auditLogRepository.search(blankToNull(actor), blankToNull(action), blankToNull(resourceType), from, to, pageable)
                .map(AuditLogResponse::from));
    }

    @GetMapping(value = "/export", produces = "text/csv;charset=UTF-8")
    public ResponseEntity<byte[]> export(@RequestParam(required = false) String actor,
                                         @RequestParam(required = false) String action,
                                         @RequestParam(required = false) String resourceType,
                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
                                         Authentication authentication, HttpServletRequest request) {
        validateRange(from, to);
        var page = auditLogRepository.search(blankToNull(actor), blankToNull(action), blankToNull(resourceType),
                from, to, PageRequest.of(0, 10_000, Sort.by(Sort.Direction.DESC, "createdAt")));
        byte[] content = csv(page.getContent()).getBytes(StandardCharsets.UTF_8);
        auditService.record(authentication.getName(), request.getRemoteAddr(), "AUDIT_EXPORT", "AUDIT_LOG", "CSV",
                "SUCCESS", "rows=" + page.getNumberOfElements() + ", totalMatched=" + page.getTotalElements());
        String timestamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC).format(Instant.now());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=autoops-audit-" + timestamp + ".csv")
                .header("X-Export-Truncated", Boolean.toString(page.getTotalElements() > page.getNumberOfElements()))
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(content);
    }

    private String csv(List<AuditLog> logs) {
        StringBuilder result = new StringBuilder("\uFEFFid,createdAt,actor,action,resourceType,resourceId,sourceIp,result,details\r\n");
        for (AuditLog log : logs) {
            appendRow(result, log.getId(), log.getCreatedAt(), log.getActor(), log.getAction(), log.getResourceType(),
                    log.getResourceId(), log.getSourceIp(), log.getResult(), log.getDetails());
        }
        return result.toString();
    }

    private void appendRow(StringBuilder target, Object... values) {
        for (int index = 0; index < values.length; index++) {
            if (index > 0) target.append(',');
            String value = values[index] == null ? "" : values[index].toString();
            if (!value.isEmpty() && "=+-@".indexOf(value.charAt(0)) >= 0) value = "'" + value;
            target.append('"').append(value.replace("\"", "\"\"")).append('"');
        }
        target.append("\r\n");
    }

    private void validateRange(Instant from, Instant to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "开始时间不能晚于结束时间");
        }
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
