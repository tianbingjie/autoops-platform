package com.company.ops.asset.importer.service;

import com.company.ops.asset.dto.CreateAssetRequest;
import com.company.ops.asset.entity.AssetCriticality;
import com.company.ops.asset.entity.AssetEnvironment;
import com.company.ops.asset.entity.AssetStatus;
import com.company.ops.asset.importer.dto.AssetImportCommitResponse;
import com.company.ops.asset.importer.dto.AssetImportPreviewResponse;
import com.company.ops.asset.importer.dto.AssetImportRowPreview;
import com.company.ops.asset.importer.entity.AssetImportBatch;
import com.company.ops.asset.importer.entity.AssetImportStatus;
import com.company.ops.asset.importer.repository.AssetImportBatchRepository;
import com.company.ops.asset.repository.AssetRepository;
import com.company.ops.asset.service.AssetService;
import com.company.ops.audit.service.AuditService;
import com.company.ops.common.exception.ApiException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Service
public class AssetImportService {
    private static final long MAX_FILE_BYTES = 1024 * 1024;
    private static final int MAX_ROWS = 500;
    private static final List<String> HEADERS = List.of("assetCode", "hostname", "managementIp", "sshPort",
            "osType", "osVersion", "environment", "criticality", "status", "businessUnit", "owner",
            "dataCenter", "zone", "description", "tags");

    private final AssetImportBatchRepository batchRepository;
    private final AssetRepository assetRepository;
    private final AssetService assetService;
    private final AuditService auditService;
    private final Validator validator;
    private final ObjectMapper objectMapper;

    public AssetImportService(AssetImportBatchRepository batchRepository, AssetRepository assetRepository,
                              AssetService assetService, AuditService auditService, Validator validator,
                              ObjectMapper objectMapper) {
        this.batchRepository = batchRepository;
        this.assetRepository = assetRepository;
        this.assetService = assetService;
        this.auditService = auditService;
        this.validator = validator;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public AssetImportPreviewResponse preview(MultipartFile file, String actor, String sourceIp) {
        String filename = safeFilename(file.getOriginalFilename());
        if (file.isEmpty()) throw badRequest("请选择非空 CSV 文件");
        if (file.getSize() > MAX_FILE_BYTES) throw badRequest("CSV 文件不能超过 1 MB");
        String text = decode(file);
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        List<List<String>> csvRows = AssetCsvParser.parse(text);
        if (csvRows.size() < 2) throw badRequest("CSV 至少需要表头和一行资产数据");
        List<String> headers = csvRows.get(0).stream().map(String::trim).toList();
        if (!headers.equals(HEADERS)) {
            throw badRequest("CSV 表头不正确，请下载平台模板后填写");
        }
        if (csvRows.size() - 1 > MAX_ROWS) throw badRequest("单次最多导入 500 行资产");

        Set<String> seenCodes = new HashSet<>();
        Set<String> seenHosts = new HashSet<>();
        Set<String> seenIps = new HashSet<>();
        List<AssetImportRowPreview> previews = new ArrayList<>();
        List<Map<String, String>> payload = new ArrayList<>();
        for (int index = 1; index < csvRows.size(); index++) {
            List<String> columns = csvRows.get(index);
            Map<String, String> values = new LinkedHashMap<>();
            for (int column = 0; column < HEADERS.size(); column++) {
                values.put(HEADERS.get(column), column < columns.size() ? columns.get(column).trim() : "");
            }
            List<String> errors = new ArrayList<>();
            if (columns.size() != HEADERS.size()) errors.add("列数应为 " + HEADERS.size() + "，实际为 " + columns.size());
            CreateAssetRequest request = toRequest(values, errors);
            if (request != null) {
                validator.validate(request).stream()
                        .sorted(java.util.Comparator.comparing(value -> value.getPropertyPath().toString()))
                        .map(this::violationMessage).forEach(errors::add);
                validateIp(request.managementIp(), errors);
                duplicate(seenCodes, request.assetCode(), "资产编号在文件中重复", errors);
                duplicate(seenHosts, request.hostname().toLowerCase(Locale.ROOT), "主机名在文件中重复", errors);
                duplicate(seenIps, request.managementIp(), "管理 IP 在文件中重复", errors);
                if (assetRepository.existsByAssetCode(request.assetCode())) errors.add("资产编号已存在");
                if (assetRepository.existsByHostname(request.hostname().toLowerCase(Locale.ROOT))) errors.add("主机名已存在");
                if (assetRepository.existsByManagementIp(request.managementIp())) errors.add("管理 IP 已存在");
            }
            Map<String, String> immutableValues = Map.copyOf(values);
            payload.add(immutableValues);
            previews.add(new AssetImportRowPreview(index + 1, immutableValues, List.copyOf(errors)));
        }
        int invalid = (int) previews.stream().filter(row -> !row.valid()).count();
        Instant expiresAt = Instant.now().plus(30, ChronoUnit.MINUTES);
        String batchId = UUID.randomUUID().toString();
        batchRepository.save(new AssetImportBatch(batchId, actor, filename, previews.size(),
                previews.size() - invalid, invalid, writePayload(payload), expiresAt));
        auditService.record(actor, sourceIp, "ASSET_IMPORT_PREVIEW", "ASSET_IMPORT", batchId, "SUCCESS",
                "filename=" + filename + ", total=" + previews.size() + ", invalid=" + invalid);
        return new AssetImportPreviewResponse(batchId, filename, previews.size(), previews.size() - invalid,
                invalid, expiresAt, previews);
    }

    @Transactional
    public AssetImportCommitResponse commit(String batchId, String actor, String sourceIp) {
        AssetImportBatch batch = batchRepository.findLockedById(batchId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "导入预检批次不存在"));
        if (!batch.getCreatedBy().equals(actor)) throw new ApiException(HttpStatus.FORBIDDEN, "只能提交本人创建的导入批次");
        if (batch.getStatus() != AssetImportStatus.PREVIEWED) throw conflict("该导入批次已经提交");
        if (batch.getExpiresAt().isBefore(Instant.now())) throw conflict("导入预检已过期，请重新上传预检");
        if (batch.getInvalidRows() > 0) throw conflict("预检存在错误行，不能提交导入");

        List<Map<String, String>> rows = readPayload(batch.getPayloadJson());
        for (Map<String, String> values : rows) {
            List<String> errors = new ArrayList<>();
            CreateAssetRequest request = toRequest(values, errors);
            if (request == null || !errors.isEmpty()) throw conflict("预检数据已失效，请重新上传预检");
            assetService.create(request, actor, sourceIp);
        }
        batch.commit();
        auditService.record(actor, sourceIp, "ASSET_IMPORT_COMMIT", "ASSET_IMPORT", batchId, "SUCCESS",
                "filename=" + batch.getSourceFilename() + ", created=" + rows.size());
        return new AssetImportCommitResponse(batchId, rows.size(), batch.getStatus().name(), batch.getCommittedAt());
    }

    private CreateAssetRequest toRequest(Map<String, String> value, List<String> errors) {
        try {
            int sshPort = Integer.parseInt(value.get("sshPort"));
            return new CreateAssetRequest(value.get("assetCode"), value.get("hostname"), value.get("managementIp"),
                    sshPort, value.get("osType"), nullable(value.get("osVersion")),
                    AssetEnvironment.valueOf(value.get("environment").toUpperCase(Locale.ROOT)),
                    AssetCriticality.valueOf(value.get("criticality").toUpperCase(Locale.ROOT)),
                    AssetStatus.valueOf(value.get("status").toUpperCase(Locale.ROOT)), value.get("businessUnit"),
                    value.get("owner"), value.get("dataCenter"), nullable(value.get("zone")),
                    nullable(value.get("description")), tags(value.get("tags")));
        } catch (NumberFormatException exception) {
            errors.add("sshPort 必须是整数");
        } catch (IllegalArgumentException exception) {
            errors.add("环境、重要等级或生命周期枚举值不正确");
        } catch (NullPointerException exception) {
            errors.add("缺少必要字段");
        }
        return null;
    }

    private void validateIp(String value, List<String> errors) {
        if (value == null || value.isBlank()) return;
        try {
            if (value.contains(":")) {
                if (!(InetAddress.getByName(value) instanceof Inet6Address)) throw new IllegalArgumentException();
            } else {
                String[] octets = value.split("\\.", -1);
                if (octets.length != 4) throw new IllegalArgumentException();
                for (String octet : octets) {
                    if (octet.isEmpty() || Integer.parseInt(octet) > 255 || Integer.parseInt(octet) < 0) {
                        throw new IllegalArgumentException();
                    }
                }
            }
        } catch (Exception exception) {
            errors.add("managementIp 格式不正确");
        }
    }

    private void duplicate(Set<String> seen, String value, String message, List<String> errors) {
        if (value != null && !value.isBlank() && !seen.add(value)) errors.add(message);
    }

    private String violationMessage(ConstraintViolation<CreateAssetRequest> violation) {
        return violation.getPropertyPath() + " " + violation.getMessage();
    }

    private Set<String> tags(String value) {
        if (value == null || value.isBlank()) return Set.of();
        Set<String> result = new LinkedHashSet<>();
        for (String tag : value.split("\\|", -1)) if (!tag.isBlank()) result.add(tag.trim());
        return result;
    }

    private String decode(MultipartFile file) {
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(file.getBytes())).toString();
        } catch (CharacterCodingException exception) {
            throw badRequest("CSV 必须使用 UTF-8 编码");
        } catch (Exception exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CSV 文件读取失败");
        }
    }

    private String safeFilename(String value) {
        String filename = value == null || value.isBlank() ? "assets.csv" : value.replace('\\', '/');
        filename = filename.substring(filename.lastIndexOf('/') + 1).trim();
        if (!filename.toLowerCase(Locale.ROOT).endsWith(".csv")) throw badRequest("只支持 .csv 文件");
        return filename.length() <= 255 ? filename : filename.substring(filename.length() - 255);
    }

    private String writePayload(List<Map<String, String>> rows) {
        try { return objectMapper.writeValueAsString(rows); }
        catch (Exception exception) { throw new IllegalStateException("导入预检数据序列化失败", exception); }
    }

    private List<Map<String, String>> readPayload(String value) {
        try { return objectMapper.readValue(value, new TypeReference<>() {}); }
        catch (Exception exception) { throw new IllegalStateException("导入预检数据读取失败", exception); }
    }

    private String nullable(String value) { return value == null || value.isBlank() ? null : value; }
    private ApiException badRequest(String message) { return new ApiException(HttpStatus.BAD_REQUEST, message); }
    private ApiException conflict(String message) { return new ApiException(HttpStatus.CONFLICT, message); }
}
