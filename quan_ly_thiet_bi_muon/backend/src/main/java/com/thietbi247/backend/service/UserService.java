package com.thietbi247.backend.service;

import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.constant.RoleType;
import com.thietbi247.backend.dto.request.UserCreateRequest;
import com.thietbi247.backend.dto.responsitory.UserResponse;
import com.thietbi247.backend.entity.Role;
import com.thietbi247.backend.entity.User;
import com.thietbi247.backend.exception.AppException;
import com.thietbi247.backend.mapper.UserMapper;
import com.thietbi247.backend.repository.RoleRepository;
import com.thietbi247.backend.repository.UserRepository;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PostAuthorize;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional
@RequiredArgsConstructor
@Slf4j
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)

public class UserService {
    UserMapper mapper;
    UserRepository repository;
    RoleRepository roleRepository;
    PasswordEncoder passwordEncoder;

    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse createUser(UserCreateRequest request) {
        if (request.getPassword() == null) {
            throw new AppException(ErrorCode.PASSWORD_TOO_SHORT);
        }
        if (request.getEmail() != null && repository.existsByEmail(request.getEmail())) {
            throw new AppException(ErrorCode.EMAIL_EXISTS);
        }

        if (!repository.findByUserName(request.getUserName()).isEmpty()) {
            throw new AppException(ErrorCode.EMPLOYEE_EXISTS);
        }

        User user = mapper.toUser(request);
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setRoles(resolveRoles(request.getRoles()));

        repository.save(user);
        return mapper.toUserResponse(user);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public void deleteUser(String id) {
        User user = repository.findById(id).orElseThrow(()
                -> new AppException(ErrorCode.EMPLOYEE_NOT_EXISTS));
        repository.delete(user);
    }

    @PostAuthorize("hasRole('ADMIN')")
    public UserResponse getUser(String id) {
        log.info("In method getUser");
        User user = repository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.EMPLOYEE_NOT_EXISTS));
        return mapper.toUserResponse(user);
    }


    public UserResponse getMyInfo() {
        var info = SecurityContextHolder.getContext().getAuthentication();
        User user = repository.findByUserName(info.getName()).orElseThrow(() ->
                new AppException(ErrorCode.EMPLOYEE_NOT_EXISTS));
        return mapper.toUserResponse(user);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public void deleteAllUser() {
        repository.deleteAll();
    }

    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse updateUser(String id, UserCreateRequest request) {
        // Giữ hỗ trợ cho client cũ tìm nhân viên theo email.
        if (id == null && (request.getEmail() == null || request.getEmail().isBlank())) {
            throw new AppException(ErrorCode.INVALID_REQUEST);
        }
        User user = (id == null ? repository.findByEmail(request.getEmail()) : repository.findById(id))
                .orElseThrow(() -> new AppException(ErrorCode.EMPLOYEE_NOT_EXISTS));
        if (request.getEmail() != null && repository.findByEmail(request.getEmail())
                .filter(other -> !other.getId().equals(user.getId())).isPresent()) {
            throw new AppException(ErrorCode.EMAIL_EXISTS);
        }
        if (repository.findByUserName(request.getUserName())
                .filter(other -> !other.getId().equals(user.getId())).isPresent()) {
            throw new AppException(ErrorCode.EMPLOYEE_EXISTS);
        }
        mapper.updateUser(user, request);
        if (request.getRoles() != null) {
            user.setRoles(resolveRoles(request.getRoles()));
        }
        if (request.getPassword() != null) {
            user.setPassword(passwordEncoder.encode(request.getPassword()));
        }
        return mapper.toUserResponse(user);
    }

    private Set<Role> resolveRoles(List<String> names) {
        if (names == null || names.isEmpty()) {
            throw new AppException(ErrorCode.ROLE_NOT_EXISTS);
        }
        Set<Role> roles = new HashSet<>(roleRepository.findAllById(names));
        if (roles.size() != names.size()) {
            throw new AppException(ErrorCode.ROLE_NOT_EXISTS);
        }
        return roles;
    }


    @PreAuthorize("hasRole('ADMIN')")
    public List<UserResponse> getAllUser() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        log.info("Username: " + auth.getName());
        auth.getAuthorities().forEach(role -> {
            log.info(role.getAuthority());
        });
        List<User> users = repository.findAll();

        return users.stream().map(mapper::toUserResponse).collect(Collectors.toList());
    }

    @PreAuthorize("hasRole('ADMIN')")
    public List<UserResponse> getAllTechnician(){
        Set<User> technicians = repository.findAllByRoles_Name(RoleType.TECHNICIAN.name());
        if (technicians.isEmpty()) {
            new AppException(ErrorCode.EMPLOYEE_NOT_EXISTS);
        }
        return technicians.stream().map(mapper::toUserResponse).collect(Collectors.toList());
    }
}

