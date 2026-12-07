package com.company.ops.workorder;

import com.company.ops.asset.entity.Asset;
import com.company.ops.asset.repository.AssetRepository;
import com.company.ops.audit.service.AuditService;
import com.company.ops.common.dto.PageResponse;
import com.company.ops.common.exception.ApiException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WorkOrderService {
    private final WorkOrderRepository orders;
    private final WorkOrderEventRepository events;
    private final AssetRepository assets;
    private final AuditService audit;

    public WorkOrderService(WorkOrderRepository orders, WorkOrderEventRepository events,
                            AssetRepository assets, AuditService audit) {
        this.orders = orders;
        this.events = events;
        this.assets = assets;
        this.audit = audit;
    }

    @Transactional
    public WorkOrderResponse create(CreateWorkOrderRequest request, String actor, String sourceIp) {
        if (request.plannedStart() != null && request.plannedEnd() != null
                && !request.plannedEnd().isAfter(request.plannedStart())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "计划结束时间必须晚于开始时间");
        }
        List<Asset> found = assets.findAllById(request.assetIds());
        if (found.size() != request.assetIds().size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "部分关联资产不存在");
        }
        String orderNo = prefix(request.type())
                + DateTimeFormatter.ofPattern("yyyyMMddHHmmss").withZone(ZoneOffset.UTC).format(Instant.now())
                + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        WorkOrder workOrder = orders.save(new WorkOrder(orderNo, request.type(), request.priority(),
                request.title().trim(), request.description().trim(), actor, trim(request.assignee()),
                request.plannedStart(), request.plannedEnd(), request.slaDueAt(), request.relatedJobId(),
                new LinkedHashSet<>(request.assetIds())));
        event(workOrder, actor, "CREATE",
                request.type() == WorkOrderType.CHANGE ? "变更已提交审批" : "工单已创建");
        audit.record(actor, sourceIp, "WORK_ORDER_CREATE", "WORK_ORDER", workOrder.getId().toString(),
                "SUCCESS", "orderNo=" + orderNo);
        return response(workOrder);
    }

    @Transactional(readOnly = true)
    public PageResponse<WorkOrderResponse> list(WorkOrderType type, WorkOrderStatus status, Pageable pageable) {
        return PageResponse.from(orders.search(type, status, pageable).map(this::response));
    }

    @Transactional(readOnly = true)
    public WorkOrderResponse get(Long id) {
        return response(require(id));
    }

    @Transactional
    public WorkOrderResponse approve(Long id, boolean approved, WorkOrderActionRequest request,
                                     String actor, String sourceIp) {
        WorkOrder workOrder = requireVersion(id, request.version());
        if (workOrder.getType() != WorkOrderType.CHANGE
                || workOrder.getStatus() != WorkOrderStatus.PENDING_APPROVAL) {
            throw new ApiException(HttpStatus.CONFLICT, "工单当前状态不能审批");
        }
        if (workOrder.getRequester().equals(actor)) {
            throw new ApiException(HttpStatus.CONFLICT, "申请人不能审批自己的变更");
        }
        workOrder.approve(approved, actor);
        event(workOrder, actor, approved ? "APPROVE" : "REJECT", trim(request.comment()));
        audit.record(actor, sourceIp, approved ? "WORK_ORDER_APPROVE" : "WORK_ORDER_REJECT",
                "WORK_ORDER", id.toString(), "SUCCESS", null);
        return response(workOrder);
    }

    @Transactional
    public WorkOrderResponse transition(Long id, String action, WorkOrderActionRequest request,
                                        String actor, String sourceIp) {
        WorkOrder workOrder = requireVersion(id, request.version());
        switch (action) {
            case "start" -> {
                if (!(workOrder.getStatus() == WorkOrderStatus.OPEN
                        || workOrder.getStatus() == WorkOrderStatus.APPROVED)) conflict();
                workOrder.start();
            }
            case "resolve" -> {
                if (workOrder.getStatus() != WorkOrderStatus.IN_PROGRESS) conflict();
                workOrder.resolve();
            }
            case "close" -> {
                if (workOrder.getStatus() != WorkOrderStatus.RESOLVED) conflict();
                workOrder.close();
            }
            case "comment" -> { }
            default -> throw new ApiException(HttpStatus.BAD_REQUEST, "不支持的工单动作");
        }
        event(workOrder, actor, action.toUpperCase(), trim(request.comment()));
        audit.record(actor, sourceIp, "WORK_ORDER_" + action.toUpperCase(), "WORK_ORDER", id.toString(),
                "SUCCESS", null);
        return response(workOrder);
    }

    private void conflict() {
        throw new ApiException(HttpStatus.CONFLICT, "工单当前状态不能执行此操作");
    }

    private void event(WorkOrder workOrder, String actor, String action, String comment) {
        events.save(new WorkOrderEvent(workOrder.getId(), actor, action, comment));
    }

    private WorkOrder require(Long id) {
        return orders.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "工单不存在"));
    }

    private WorkOrder requireVersion(Long id, long version) {
        WorkOrder workOrder = require(id);
        if (workOrder.getVersion() != version) {
            throw new ApiException(HttpStatus.CONFLICT, "工单已被其他用户更新");
        }
        return workOrder;
    }

    private WorkOrderResponse response(WorkOrder workOrder) {
        return WorkOrderResponse.from(workOrder,
                events.findByWorkOrderIdOrderByCreatedAt(workOrder.getId()));
    }

    private String trim(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String prefix(WorkOrderType type) {
        return switch (type) {
            case CHANGE -> "CHG";
            case INCIDENT -> "INC";
            case SERVICE_REQUEST -> "REQ";
        };
    }
}
