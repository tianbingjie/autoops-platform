package com.company.ops.user.controller;

import com.company.ops.user.dto.RoleResponse;
import com.company.ops.user.repository.RoleRepository;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/roles")
public class RoleController {
    private final RoleRepository roleRepository;

    public RoleController(RoleRepository roleRepository) {
        this.roleRepository = roleRepository;
    }

    @GetMapping
    public List<RoleResponse> list() {
        return roleRepository.findAll(Sort.by("code")).stream().map(RoleResponse::from).toList();
    }
}
