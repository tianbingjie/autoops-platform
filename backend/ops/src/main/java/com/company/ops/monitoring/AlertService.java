package com.company.ops.monitoring;

import com.company.ops.audit.service.AuditService;
import com.company.ops.common.dto.PageResponse;
import com.company.ops.common.exception.ApiException;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.company.ops.workorder.*;
import java.time.temporal.ChronoUnit;

@Service
public class AlertService {
    private final AlertRuleRepository ruleRepository;
    private final AlertEventRepository eventRepository;
    private final AuditService audit;
    private final WorkOrderService workOrders;
    public AlertService(AlertRuleRepository ruleRepository,AlertEventRepository eventRepository,AuditService audit,WorkOrderService workOrders){this.ruleRepository=ruleRepository;this.eventRepository=eventRepository;this.audit=audit;this.workOrders=workOrders;}
    @Transactional public AlertRuleResponse createRule(CreateAlertRuleRequest r,String actor,String ip){String name=r.name().trim();if(ruleRepository.existsByName(name))throw new ApiException(HttpStatus.CONFLICT,"告警规则名称已存在");AlertRule rule=ruleRepository.save(new AlertRule(name,r.metric(),r.operator(),r.threshold(),r.durationSeconds(),r.severity(),r.environment(),trim(r.businessUnit()),r.enabled(),r.webhookEnabled(),actor));audit.record(actor,ip,"ALERT_RULE_CREATE","ALERT_RULE",rule.getId().toString(),"SUCCESS","name="+name);return AlertRuleResponse.from(rule);}
    @Transactional public AlertRuleResponse updateRule(Long id,CreateAlertRuleRequest r,long version,String actor,String ip){AlertRule rule=requireRule(id);if(rule.getVersion()!=version)throw new ApiException(HttpStatus.CONFLICT,"告警规则已被其他用户修改");rule.update(r.metric(),r.operator(),r.threshold(),r.durationSeconds(),r.severity(),r.environment(),trim(r.businessUnit()),r.enabled(),r.webhookEnabled());audit.record(actor,ip,"ALERT_RULE_UPDATE","ALERT_RULE",id.toString(),"SUCCESS",null);return AlertRuleResponse.from(rule);}
    @Transactional(readOnly=true) public List<AlertRuleResponse> rules(){return ruleRepository.findAll(Sort.by("name")).stream().map(AlertRuleResponse::from).toList();}
    @Transactional(readOnly=true) public PageResponse<AlertEventResponse> events(AlertStatus status,AlertSeverity severity,Long assetId,Pageable pageable){return PageResponse.from(eventRepository.search(status,severity,assetId,pageable).map(AlertEventResponse::from));}
    @Transactional public AlertEventResponse acknowledge(Long id,String actor,String ip,String comment){AlertEvent e=requireEvent(id);if(e.getStatus()!=AlertStatus.FIRING)throw new ApiException(HttpStatus.CONFLICT,"只有触发中的告警可以确认");e.acknowledge(actor,trim(comment),Instant.now());audit.record(actor,ip,"ALERT_ACKNOWLEDGE","ALERT_EVENT",id.toString(),"SUCCESS","comment="+safe(comment));return AlertEventResponse.from(e);}
    @Transactional public AlertEventResponse resolve(Long id,String actor,String ip,String comment){AlertEvent e=requireEvent(id);if(!e.isActive())throw new ApiException(HttpStatus.CONFLICT,"告警已经恢复");e.resolve(Instant.now());audit.record(actor,ip,"ALERT_RESOLVE","ALERT_EVENT",id.toString(),"SUCCESS","comment="+safe(comment));return AlertEventResponse.from(e);}
    @Transactional public AlertEventResponse silence(Long id,Instant until,String actor,String ip,String comment){if(until==null||!until.isAfter(Instant.now()))throw new ApiException(HttpStatus.BAD_REQUEST,"静默截止时间必须晚于当前时间");AlertEvent e=requireEvent(id);if(!e.isActive())throw new ApiException(HttpStatus.CONFLICT,"已恢复告警不能静默");e.silence(until,trim(comment));audit.record(actor,ip,"ALERT_SILENCE","ALERT_EVENT",id.toString(),"SUCCESS","until="+until+", comment="+safe(comment));return AlertEventResponse.from(e);}
    @Transactional public WorkOrderResponse createIncident(Long id,String actor,String ip){AlertEvent e=requireEvent(id);if(e.getStatus()==AlertStatus.PENDING)throw new ApiException(HttpStatus.CONFLICT,"待确认阈值的告警不能转故障");if(e.getWorkOrderId()!=null)return workOrders.get(e.getWorkOrderId());WorkOrderPriority priority=e.getSeverity()==AlertSeverity.CRITICAL?WorkOrderPriority.URGENT:e.getSeverity()==AlertSeverity.WARNING?WorkOrderPriority.HIGH:WorkOrderPriority.MEDIUM;long slaHours=priority==WorkOrderPriority.URGENT?2:priority==WorkOrderPriority.HIGH?8:24;WorkOrderResponse order=workOrders.create(new CreateWorkOrderRequest(WorkOrderType.INCIDENT,priority,"告警故障："+e.getRule().getName(),e.getSummary(),null,java.util.Set.of(e.getAssetId()),null,null,Instant.now().plus(slaHours,ChronoUnit.HOURS),null),actor,ip);e.linkWorkOrder(order.id());audit.record(actor,ip,"ALERT_TO_INCIDENT","ALERT_EVENT",id.toString(),"SUCCESS","workOrderId="+order.id());return order;}
    private AlertRule requireRule(Long id){return ruleRepository.findById(id).orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"告警规则不存在"));}
    private AlertEvent requireEvent(Long id){return eventRepository.findById(id).orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"告警事件不存在"));}
    private String trim(String s){return s==null||s.isBlank()?null:s.trim();}private String safe(String s){return s==null?"":s.replaceAll("[\\r\\n]"," ");}
}
