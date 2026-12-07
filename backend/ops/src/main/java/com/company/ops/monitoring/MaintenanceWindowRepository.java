package com.company.ops.monitoring;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
public interface MaintenanceWindowRepository extends JpaRepository<MaintenanceWindow,Long>{List<MaintenanceWindow> findByEnabledTrueAndStartsAtLessThanEqualAndEndsAtGreaterThan(Instant now1,Instant now2);}
