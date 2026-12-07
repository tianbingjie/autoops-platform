package com.company.ops.monitoring;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
public interface AlertRuleRepository extends JpaRepository<AlertRule,Long>{List<AlertRule> findByEnabledTrue();boolean existsByName(String name);}
