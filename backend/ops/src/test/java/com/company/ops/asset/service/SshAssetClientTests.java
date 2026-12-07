package com.company.ops.asset.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import net.schmizz.sshj.transport.verification.FingerprintVerifier;
import org.junit.jupiter.api.Test;

class SshAssetClientTests {
    @Test
    void sha256FingerprintIsAcceptedBySshjVerifier() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();

        String fingerprint = SshAssetClient.sha256Fingerprint(pair.getPublic());

        assertThat(fingerprint).matches("SHA256:[A-Za-z0-9+/]{43}");
        assertThat(FingerprintVerifier.getInstance(fingerprint)
                .verify("asset.example", 22, pair.getPublic())).isTrue();
    }
}
