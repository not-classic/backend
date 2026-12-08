package com.notclassic.content.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.notclassic.content.infrastructure.SiteSettingRepository;
import com.notclassic.shared.api.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class SettingsServiceTest {

    private final SettingsService service = new SettingsService(mock(SiteSettingRepository.class), new ObjectMapper());

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "whatsapp.invite.url | https://chat.whatsapp.com/AbCdEf123456",
            "checkout.cod.enabled | false",
            "currency.rate.XOF_EUR | 655.957",
            "order.reservation.minutes | 15",
            "home.hero.media_url | /brand/hero.webp",
            "home.hero.media_url | https://cdn.notclassic.com/hero.mp4",
            "home.hero.type | VIDEO",
            "admin.notification.email | ops@notclassic.com",
            "home.philosophy.title | {\"fr\":\"Titre\",\"en\":\"Title\"}",
            "checkout.cod.cities | Ouagadougou,Bobo-Dioulasso"
    })
    void acceptsValidValues(String key, String value) {
        assertThatCode(() -> service.validate(key, value)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "whatsapp.invite.url | https://evil.example.com/chat",
            "whatsapp.invite.url | http://chat.whatsapp.com/AbCdEf123456",
            "checkout.cod.enabled | yes",
            "currency.rate.XOF_EUR | -1",
            "currency.rate.XOF_EUR | abc",
            "order.reservation.minutes | 2",
            "home.hero.media_url | javascript:alert(1)",
            "home.hero.type | video",
            "admin.notification.email | not-an-email",
            "home.philosophy.title | {\"en\":\"Only english\"}",
            "home.philosophy.body | not json"
    })
    void rejectsInvalidValues(String key, String value) {
        assertThatThrownBy(() -> service.validate(key, value)).isInstanceOf(ApiException.class);
    }

    @Test
    void rejectsOversizedValues() {
        assertThatThrownBy(() -> service.validate("checkout.cod.cities", "x".repeat(4001)))
                .isInstanceOf(ApiException.class);
    }
}
