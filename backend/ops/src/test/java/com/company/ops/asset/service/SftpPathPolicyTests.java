package com.company.ops.asset.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.company.ops.common.exception.ApiException;
import org.junit.jupiter.api.Test;

class SftpPathPolicyTests {
    @Test
    void normalizesAbsoluteLinuxPaths() {
        assertThat(SftpPathPolicy.requireAbsolute(" /tmp//release/./app.jar ", "路径"))
                .isEqualTo("/tmp/release/app.jar");
        assertThat(SftpPathPolicy.isWithin("/home/autoops/release/app.jar", "/home")).isTrue();
        assertThat(SftpPathPolicy.isWithin("/home-backup/app.jar", "/home")).isFalse();
    }

    @Test
    void rejectsTraversalRelativeAndControlPaths() {
        assertThatThrownBy(() -> SftpPathPolicy.requireAbsolute("/tmp/../etc/shadow", "路径"))
                .isInstanceOf(ApiException.class).hasMessageContaining("不能包含 ..");
        assertThatThrownBy(() -> SftpPathPolicy.requireAbsolute("tmp/app.jar", "路径"))
                .isInstanceOf(ApiException.class).hasMessageContaining("绝对路径");
        assertThatThrownBy(() -> SftpPathPolicy.requireAbsolute("/tmp/a\n.jar", "路径"))
                .isInstanceOf(ApiException.class).hasMessageContaining("绝对路径");
    }

    @Test
    void stripsBrowserPathButRejectsUnsafeFilenames() {
        assertThat(SftpPathPolicy.safeFilename("C:\\fakepath\\release.tar.gz")).isEqualTo("release.tar.gz");
        assertThatThrownBy(() -> SftpPathPolicy.safeFilename(".."))
                .isInstanceOf(ApiException.class).hasMessageContaining("文件名不合法");
    }
}
