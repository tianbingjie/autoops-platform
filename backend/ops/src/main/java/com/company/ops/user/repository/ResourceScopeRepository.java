package com.company.ops.user.repository;

import com.company.ops.user.entity.ResourceScope;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ResourceScopeRepository extends JpaRepository<ResourceScope, Long> {
    List<ResourceScope> findByUserUsername(String username);
    void deleteByUserId(Long userId);
}
