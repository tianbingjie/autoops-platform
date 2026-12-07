package com.company.ops.runner.repository;

import com.company.ops.runner.entity.Runner;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RunnerRepository extends JpaRepository<Runner, Long> {
    boolean existsByName(String name);
    Optional<Runner> findByName(String name);
}
