package com.company.ops.monitoring;

import com.company.ops.common.dto.PageResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import com.company.ops.workorder.WorkOrderResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class MonitoringController{
 private final AlertService alerts;private final MaintenanceWindowService maintenance;
 public MonitoringController(AlertService alerts,MaintenanceWindowService maintenance){this.alerts=alerts;this.maintenance=maintenance;}
 @GetMapping("/alert-rules") public List<AlertRuleResponse> rules(){return alerts.rules();}
 @PostMapping("/alert-rules") public AlertRuleResponse createRule(@Valid @RequestBody CreateAlertRuleRequest r,Authentication a,HttpServletRequest h){return alerts.createRule(r,a.getName(),h.getRemoteAddr());}
 @PutMapping("/alert-rules/{id}") public AlertRuleResponse updateRule(@PathVariable Long id,@RequestParam long version,@Valid @RequestBody CreateAlertRuleRequest r,Authentication a,HttpServletRequest h){return alerts.updateRule(id,r,version,a.getName(),h.getRemoteAddr());}
 @GetMapping("/alerts") public PageResponse<AlertEventResponse> events(@RequestParam(required=false)AlertStatus status,@RequestParam(required=false)AlertSeverity severity,@RequestParam(required=false)Long assetId,Pageable p){return alerts.events(status,severity,assetId,p);}
 @PostMapping("/alerts/{id}/acknowledge") public AlertEventResponse acknowledge(@PathVariable Long id,@RequestBody(required=false)AlertActionRequest r,Authentication a,HttpServletRequest h){return alerts.acknowledge(id,a.getName(),h.getRemoteAddr(),r==null?null:r.comment());}
 @PostMapping("/alerts/{id}/resolve") public AlertEventResponse resolve(@PathVariable Long id,@RequestBody(required=false)AlertActionRequest r,Authentication a,HttpServletRequest h){return alerts.resolve(id,a.getName(),h.getRemoteAddr(),r==null?null:r.comment());}
 @PostMapping("/alerts/{id}/silence") public AlertEventResponse silence(@PathVariable Long id,@Valid @RequestBody AlertActionRequest r,Authentication a,HttpServletRequest h){return alerts.silence(id,r.until(),a.getName(),h.getRemoteAddr(),r.comment());}
 @PostMapping("/alerts/{id}/incident") public WorkOrderResponse incident(@PathVariable Long id,Authentication a,HttpServletRequest h){return alerts.createIncident(id,a.getName(),h.getRemoteAddr());}
 @GetMapping("/maintenance-windows") public List<MaintenanceWindowResponse> windows(){return maintenance.list();}
 @PostMapping("/maintenance-windows") public MaintenanceWindowResponse createWindow(@Valid @RequestBody CreateMaintenanceWindowRequest r,Authentication a,HttpServletRequest h){return maintenance.create(r,a.getName(),h.getRemoteAddr());}
 @PostMapping("/maintenance-windows/{id}/disable") public MaintenanceWindowResponse disableWindow(@PathVariable Long id,Authentication a,HttpServletRequest h){return maintenance.disable(id,a.getName(),h.getRemoteAddr());}
}
