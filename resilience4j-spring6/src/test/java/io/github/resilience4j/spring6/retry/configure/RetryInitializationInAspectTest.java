package io.github.resilience4j.spring6.retry.configure;

import io.github.resilience4j.common.retry.monitoring.RetryConfigDiagnostics;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import io.github.resilience4j.core.ConfigurationNotFoundException;
import io.github.resilience4j.retry.RetryRegistry;
import io.github.resilience4j.spring6.TestDummyService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.util.ArrayList;
import java.util.List;

import static io.github.resilience4j.spring6.TestDummyService.BACKEND;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(SpringExtension.class)
@SpringBootTest(properties = {
        "logging.level.io.github.resilience4j.retry.configure=debug",
        "spring.main.allow-bean-definition-overriding=true"
})
class RetryInitializationInAspectTest {

    @TestConfiguration
    static class TestConfig {

        @Bean
        public RetryRegistry retryRegistry() {

            RetryConfig retryConfig = RetryConfig.custom()
                    .maxAttempts(4)     // more than the default
                    .failAfterMaxAttempts(true)
                    .build();

            return RetryRegistry.custom()
                    .withRetryConfig(RetryConfig.ofDefaults())
                    .addRetryConfig(BACKEND, retryConfig)
                    .build();
        }
    }

    @Autowired
    @Qualifier("retryDummyService")
    TestDummyService testDummyService;

    @Autowired
    RetryRegistry registry;

    @Autowired
    RetryConfigurationProperties retryConfigurationProperties;

    @BeforeEach
    void setUp() {
        // ensure no retries are initialized
        assertThat(registry.getAllRetries()).isEmpty();
    }

    @AfterEach
    void tearDown() throws Exception {
        registry.getAllRetries().stream().map(Retry::getName).forEach(registry::remove);
    }

    @Test
    void testCorrectConfigIsUsedInAspect() {

        assertThat(testDummyService.syncSuccess()).isEqualTo("ok");
    }

    @Test
    void testSpelWithoutConfiguration() {
        assertThat(testDummyService.spelSyncNoCfg("foo")).isEqualTo("foo");

        assertThat(registry.getAllRetries()).hasSize(1).first()
                .matches(retry ->  retry.getName().equals("foo"))
                .matches(timeLimiter -> timeLimiter.getRetryConfig() == registry.getDefaultConfig());

        // the silent fallback to the default config is also counted, so it can be alerted on
        List<RetryConfigDiagnostics.Entry> entries = new ArrayList<>();
        retryConfigurationProperties.diagnostics().addListener(entries::add);
        assertThat(entries).filteredOn(entry -> entry.kind() == RetryConfigDiagnostics.Kind.UNCONFIGURED)
                .extracting(RetryConfigDiagnostics.Entry::name).contains("foo");
    }

    @Test
    void testSpelWithConfiguration() {
        assertThat(testDummyService.spelSyncWithCfg("foo")).isEqualTo("foo");

        assertThat(registry.getAllRetries()).hasSize(1).first()
                .matches(retry ->  retry.getName().equals("foo"))
                .matches(timeLimiter -> timeLimiter.getRetryConfig() == registry.getConfiguration(BACKEND).orElse(null));
    }

    @Test
    void testStrictRejectsRetryWithoutConfiguration() {
        retryConfigurationProperties.setStrict(true);
        try {
            assertThatThrownBy(() -> testDummyService.spelSyncNoCfg("foo"))
                .isInstanceOf(ConfigurationNotFoundException.class);
            assertThat(registry.getAllRetries()).isEmpty();
        } finally {
            retryConfigurationProperties.setStrict(false);
        }
    }
}
