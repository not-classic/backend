package com.notclassic.studio.application;

import com.notclassic.shared.api.ApiException;
import org.junit.jupiter.api.Test;

import java.util.Base64;
import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CustomizationServiceTest {

    @Test
    void decodesPngDataUrlsAndRejectsEverythingElse() {
        byte[] bytes = {1, 2, 3};
        String ok = "data:image/png;base64," + Base64.getEncoder().encodeToString(bytes);
        assertThat(CustomizationService.decodePreview(ok)).containsExactly(1, 2, 3);

        assertThatThrownBy(() -> CustomizationService.decodePreview("data:image/svg+xml;base64,PHN2Zz4="))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> CustomizationService.decodePreview("data:image/png;base64,%%%"))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> CustomizationService.decodePreview(null)).isInstanceOf(ApiException.class);

        String tooBig = "data:image/png;base64," + Base64.getEncoder().encodeToString(new byte[CustomizationService.MAX_PREVIEW_BYTES + 1]);
        assertThatThrownBy(() -> CustomizationService.decodePreview(tooBig))
                .isInstanceOf(ApiException.class).hasMessageContaining("3 MB");
    }

    @Test
    void shareTokensAreShortUniqueAndUnambiguous() {
        Set<String> tokens = new HashSet<>();
        for (int i = 0; i < 2_000; i++) {
            String token = CustomizationService.newShareToken();
            assertThat(token).matches("nc-[a-zA-Z2-9]{10}").doesNotContain("0", "O", "l", "1", "I");
            tokens.add(token);
        }
        assertThat(tokens).hasSize(2_000);
    }
}
