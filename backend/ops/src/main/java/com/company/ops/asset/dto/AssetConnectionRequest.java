package com.company.ops.asset.dto;

import com.company.ops.asset.entity.SshAuthType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record AssetConnectionRequest(
        @NotNull SshAuthType authType,
        @NotBlank @Size(max = 64)
        @Pattern(regexp = "^[A-Za-z_][A-Za-z0-9._-]{0,63}$", message = "SSH 用户名格式不正确")
        String username,
        @Size(max = 1024) String password,
        @Size(max = 32768) String privateKey,
        @Size(max = 1024) String privateKeyPassphrase,
        @NotBlank
        @Pattern(regexp = "^SHA256:[A-Za-z0-9+/]{43}=?$", message = "必须是 SHA256 主机指纹")
        String hostKeyFingerprint,
        boolean monitoringEnabled,
        @PositiveOrZero Long version
) {
    @Override
    public String toString() {
        return "AssetConnectionRequest[authType=" + authType + ", username=" + username
                + ", password=***, privateKey=***, privateKeyPassphrase=***, hostKeyFingerprint="
                + hostKeyFingerprint + ", monitoringEnabled=" + monitoringEnabled + ", version=" + version + "]";
    }
}
