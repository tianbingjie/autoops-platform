package com.company.ops.asset.controller;

import com.company.ops.asset.dto.AssetResponse;
import com.company.ops.asset.dto.CreateAssetRequest;
import com.company.ops.asset.dto.UpdateAssetRequest;
import com.company.ops.asset.dto.UpdateAssetStatusRequest;
import com.company.ops.asset.entity.AssetEnvironment;
import com.company.ops.asset.entity.AssetStatus;
import com.company.ops.asset.entity.AssetAvailability;
import com.company.ops.asset.service.AssetService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import com.company.ops.common.dto.PageResponse;

@RestController
@RequestMapping("/api/assets")
public class AssetController {
    private final AssetService assetService;

    public AssetController(AssetService assetService) {
        this.assetService = assetService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AssetResponse create(@Valid @RequestBody CreateAssetRequest request,
                                Authentication authentication, HttpServletRequest servletRequest) {
        return assetService.create(request, authentication.getName(), servletRequest.getRemoteAddr());
    }

    @GetMapping("/{id}")
    public AssetResponse get(@PathVariable Long id, Authentication authentication) {
        return assetService.get(id, authentication.getName(), unrestricted(authentication));
    }

    @GetMapping
    public PageResponse<AssetResponse> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) AssetEnvironment environment,
            @RequestParam(required = false) AssetStatus status,
            @RequestParam(required = false) AssetAvailability availability,
            @RequestParam(required = false) String businessUnit,
            @RequestParam(required = false) String tag,
            Pageable pageable, Authentication authentication) {
        return PageResponse.from(assetService.list(keyword, environment, status, availability, businessUnit, tag, pageable,
                authentication.getName(), unrestricted(authentication)));
    }

    @PutMapping("/{id}")
    public AssetResponse update(@PathVariable Long id, @Valid @RequestBody UpdateAssetRequest request,
                                Authentication authentication, HttpServletRequest servletRequest) {
        return assetService.update(id, request, authentication.getName(), servletRequest.getRemoteAddr(),
                unrestricted(authentication));
    }

    @PatchMapping("/{id}/status")
    public AssetResponse changeStatus(@PathVariable Long id,
                                      @Valid @RequestBody UpdateAssetStatusRequest request,
                                      Authentication authentication, HttpServletRequest servletRequest) {
        return assetService.changeStatus(id, request.status(), request.version(),
                authentication.getName(), servletRequest.getRemoteAddr(), unrestricted(authentication));
    }

    private boolean unrestricted(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("asset:all"));
    }
}
