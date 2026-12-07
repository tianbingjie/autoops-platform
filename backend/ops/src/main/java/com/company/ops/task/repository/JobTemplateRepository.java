package com.company.ops.task.repository;

import com.company.ops.task.entity.JobTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobTemplateRepository extends JpaRepository<JobTemplate, Long> {
    boolean existsByName(String name);
    java.util.Optional<JobTemplate> findByName(String name);
}
