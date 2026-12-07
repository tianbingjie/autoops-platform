package com.company.ops.user.service;

import com.company.ops.common.exception.ApiException;
import com.company.ops.user.dto.UserResponse;
import com.company.ops.user.entity.User;
import com.company.ops.user.entity.UserStatus;
import com.company.ops.user.repository.UserRepository;
import com.company.ops.user.repository.RoleRepository;
import com.company.ops.user.entity.Role;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.LinkedHashSet;
import java.util.Set;

@Service
public class UserService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final RoleRepository roleRepository;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder, RoleRepository roleRepository) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.roleRepository = roleRepository;
    }

    @Transactional
    public User create(String username, String email, String rawPassword) {
        String normalizedUsername = username.trim();
        String normalizedEmail = email.trim().toLowerCase();
        if (userRepository.existsByUsername(normalizedUsername)) {
            throw new ApiException(HttpStatus.CONFLICT, "用户名已存在");
        }
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new ApiException(HttpStatus.CONFLICT, "邮箱已存在");
        }
        User user = new User(normalizedUsername, normalizedEmail, passwordEncoder.encode(rawPassword));
        user.addRole(requiredRole("VIEWER"));
        return userRepository.save(user);
    }

    @Transactional
    public User createBootstrapAdmin(String username, String email, String rawPassword) {
        return userRepository.findByUsername(username.trim()).orElseGet(() -> {
            if (rawPassword.length() < 12) {
                throw new IllegalStateException("ADMIN_PASSWORD 至少需要 12 个字符");
            }
            String normalizedEmail = email.trim().toLowerCase();
            if (userRepository.existsByEmail(normalizedEmail)) {
                throw new IllegalStateException("ADMIN_EMAIL 已被其他用户使用");
            }
            User user = new User(username.trim(), normalizedEmail, passwordEncoder.encode(rawPassword));
            user.addRole(requiredRole("ADMIN"));
            return userRepository.save(user);
        });
    }

    @Transactional(readOnly = true)
    public User findByUsername(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "用户不存在"));
    }

    @Transactional(readOnly = true)
    public UserResponse get(Long id) {
        return UserResponse.from(findEntity(id));
    }

    @Transactional(readOnly = true)
    public Page<UserResponse> list(Pageable pageable) {
        return userRepository.findAll(pageable).map(UserResponse::from);
    }

    @Transactional
    public UserResponse updateStatus(Long id, UserStatus status) {
        User user = findEntity(id);
        user.setStatus(status);
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse updateRoles(Long id, Set<String> roleCodes) {
        User user = findEntity(id);
        Set<Role> roles = new LinkedHashSet<>();
        roleCodes.forEach(code -> roles.add(requiredRole(code)));
        user.replaceRoles(roles);
        return UserResponse.from(user);
    }

    private User findEntity(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "用户不存在"));
    }

    private Role requiredRole(String code) {
        return roleRepository.findByCode(code)
                .orElseThrow(() -> new IllegalStateException("系统角色未初始化: " + code));
    }
}
