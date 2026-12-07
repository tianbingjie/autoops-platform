package com.company.ops.monitoring;
import com.company.ops.asset.entity.Asset;
import com.company.ops.audit.service.AuditService;
import com.company.ops.common.exception.ApiException;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
public class MaintenanceWindowService{
 private final MaintenanceWindowRepository repository;private final AuditService audit;
 public MaintenanceWindowService(MaintenanceWindowRepository repository,AuditService audit){this.repository=repository;this.audit=audit;}
 @Transactional public MaintenanceWindowResponse create(CreateMaintenanceWindowRequest r,String actor,String ip){if(!r.endsAt().isAfter(r.startsAt()))throw new ApiException(HttpStatus.BAD_REQUEST,"维护结束时间必须晚于开始时间");if(r.scopeType()!=MaintenanceScopeType.ALL&&(r.scopeValue()==null||r.scopeValue().isBlank()))throw new ApiException(HttpStatus.BAD_REQUEST,"该维护范围必须指定范围值");MaintenanceWindow w=repository.save(new MaintenanceWindow(r.name().trim(),r.scopeType(),trim(r.scopeValue()),r.startsAt(),r.endsAt(),r.reason().trim(),trim(r.ticketNo()),actor));audit.record(actor,ip,"MAINTENANCE_CREATE","MAINTENANCE_WINDOW",w.getId().toString(),"SUCCESS","scope="+w.getScopeType()+":"+w.getScopeValue());return MaintenanceWindowResponse.from(w);}
 @Transactional(readOnly=true) public List<MaintenanceWindowResponse> list(){return repository.findAll(Sort.by(Sort.Direction.DESC,"startsAt")).stream().map(MaintenanceWindowResponse::from).toList();}
 @Transactional public MaintenanceWindowResponse disable(Long id,String actor,String ip){MaintenanceWindow w=require(id);w.disable();audit.record(actor,ip,"MAINTENANCE_DISABLE","MAINTENANCE_WINDOW",id.toString(),"SUCCESS",null);return MaintenanceWindowResponse.from(w);}
 @Transactional(readOnly=true) public boolean isActiveFor(Asset asset,Instant at){return repository.findByEnabledTrueAndStartsAtLessThanEqualAndEndsAtGreaterThan(at,at).stream().anyMatch(w->w.covers(asset));}
 @Transactional(readOnly=true) public void assertAssetsAvailable(List<Asset> assets){Instant now=Instant.now();List<MaintenanceWindow> active=repository.findByEnabledTrueAndStartsAtLessThanEqualAndEndsAtGreaterThan(now,now);List<String> blocked=assets.stream().filter(a->active.stream().anyMatch(w->w.covers(a))).map(Asset::getAssetCode).toList();if(!blocked.isEmpty())throw new ApiException(HttpStatus.CONFLICT,"维护窗口中的资产不能执行普通作业: "+blocked);}
 private MaintenanceWindow require(Long id){return repository.findById(id).orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"维护窗口不存在"));}private String trim(String s){return s==null||s.isBlank()?null:s.trim();}
}
