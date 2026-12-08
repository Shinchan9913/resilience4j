/*
 *
 * Copyright 2026
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 *
 *
 */
package io.github.resilience4j.common.retry.configuration;

import io.github.resilience4j.common.CompositeCustomizer;
import io.github.resilience4j.common.retry.monitoring.RetryConfigDiagnostics;
import io.github.resilience4j.retry.RetryConfig;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

class CommonRetryConfigurationPropertiesTest {

    private static final Consumer<CommonRetryConfigurationProperties.InstanceProperties> WITH_WAIT_DURATION = instanceProperties -> instanceProperties.setWaitDuration(Duration.ofSeconds(1));
    private static final Consumer<CommonRetryConfigurationProperties.InstanceProperties> ENABLE_EXPONENTIAL_BACKOFF = instanceProperties -> instanceProperties.setEnableExponentialBackoff(true);
    private static final Consumer<CommonRetryConfigurationProperties.InstanceProperties> WITH_BACKOFF_MULTIPLIER = instanceProperties -> instanceProperties.setExponentialBackoffMultiplier(2.0);
    private static final Consumer<CommonRetryConfigurationProperties.InstanceProperties> WITH_EXPONENTIAL_MAX_WAIT_DURATION = instanceProperties -> instanceProperties.setExponentialMaxWaitDuration(Duration.ofSeconds(5));
    private static final Consumer<CommonRetryConfigurationProperties.InstanceProperties> ENABLE_RANDOMIZED_WAIT = instanceProperties -> instanceProperties.setEnableRandomizedWait(true);
    private static final Consumer<CommonRetryConfigurationProperties.InstanceProperties> WITH_RANDOMIZED_FACTOR = instanceProperties -> instanceProperties.setRandomizedWaitFactor(0.5);

    @Test
    void createRetryConfig_withDefault() {
        testCreateRetryConfig();
    }

    @Test
    void createRetryConfig_withWaitDuration() {
        testCreateRetryConfig(WITH_WAIT_DURATION);
    }

    @Test
    void createRetryConfig_withExponentialBackoff() {
        testCreateRetryConfig(WITH_WAIT_DURATION, ENABLE_EXPONENTIAL_BACKOFF);
    }

    @Test
    void createRetryConfig_withBackoffMultiplier() {
        testCreateRetryConfig(WITH_WAIT_DURATION, ENABLE_EXPONENTIAL_BACKOFF, WITH_BACKOFF_MULTIPLIER);
    }

    @Test
    void createRetryConfig_withExponentialMaxWaitDuration() {
        testCreateRetryConfig(WITH_WAIT_DURATION, ENABLE_EXPONENTIAL_BACKOFF, WITH_BACKOFF_MULTIPLIER, WITH_EXPONENTIAL_MAX_WAIT_DURATION);
    }

    @Test
    void createRetryConfig_withRandomizedWait() {
        testCreateRetryConfig(WITH_WAIT_DURATION, ENABLE_RANDOMIZED_WAIT);
    }

    @Test
    void createRetryConfig_withRandomizedFactor() {
        testCreateRetryConfig(WITH_WAIT_DURATION, ENABLE_RANDOMIZED_WAIT, WITH_RANDOMIZED_FACTOR);
    }

    @Test
    void createRetryConfig_withRandomizedExponentialBackoff() {
        testCreateRetryConfig(WITH_WAIT_DURATION, ENABLE_RANDOMIZED_WAIT, ENABLE_EXPONENTIAL_BACKOFF);
    }

    @Test
    void createRetryConfig_withRandomizedExponentialBackoffMultiplier() {
        testCreateRetryConfig(WITH_WAIT_DURATION, ENABLE_RANDOMIZED_WAIT, ENABLE_EXPONENTIAL_BACKOFF, WITH_BACKOFF_MULTIPLIER);
    }

    @Test
    void createRetryConfig_withRandomizedFactorExponentialBackoffMultiplier() {
        testCreateRetryConfig(WITH_WAIT_DURATION, ENABLE_RANDOMIZED_WAIT, WITH_RANDOMIZED_FACTOR, ENABLE_EXPONENTIAL_BACKOFF, WITH_BACKOFF_MULTIPLIER);
    }

    @Test
    void createRetryConfig_withRandomizedExponentialMaxWaitDuration() {
        testCreateRetryConfig(WITH_WAIT_DURATION, ENABLE_RANDOMIZED_WAIT, WITH_RANDOMIZED_FACTOR, ENABLE_EXPONENTIAL_BACKOFF, WITH_BACKOFF_MULTIPLIER, WITH_EXPONENTIAL_MAX_WAIT_DURATION);
    }

    @Test
    void strict_backoffWithoutWaitDurationOnInstance_isRejectedEvenIfBaseConfigHasIt() {
        CommonRetryConfigurationProperties properties = new CommonRetryConfigurationProperties();
        properties.setStrict(true);
        CommonRetryConfigurationProperties.InstanceProperties base = new CommonRetryConfigurationProperties.InstanceProperties();
        base.setWaitDuration(Duration.ofSeconds(1));
        properties.getConfigs().put("shared", base);
        CommonRetryConfigurationProperties.InstanceProperties instance = new CommonRetryConfigurationProperties.InstanceProperties();
        instance.setBaseConfig("shared");
        instance.setEnableExponentialBackoff(true);
        properties.getInstances().put("backend", instance);

        assertThatThrownBy(() -> properties.createRetryConfig("backend", new CompositeCustomizer<>(List.of())))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Retry 'backend'")
            .hasMessageContaining("waitDuration");
    }

    @Test
    void strict_orphanBackoffSettings_areRejected() {
        assertStrictRejects(WITH_WAIT_DURATION.andThen(WITH_BACKOFF_MULTIPLIER), "enableExponentialBackoff");
        assertStrictRejects(WITH_WAIT_DURATION.andThen(WITH_EXPONENTIAL_MAX_WAIT_DURATION), "enableExponentialBackoff");
        assertStrictRejects(WITH_WAIT_DURATION.andThen(WITH_RANDOMIZED_FACTOR), "enableRandomizedWait");
    }

    @Test
    void strict_validConfig_isAccepted() {
        CommonRetryConfigurationProperties properties = new CommonRetryConfigurationProperties();
        properties.setStrict(true);
        CommonRetryConfigurationProperties.InstanceProperties instance = new CommonRetryConfigurationProperties.InstanceProperties();
        WITH_WAIT_DURATION.andThen(ENABLE_EXPONENTIAL_BACKOFF).andThen(WITH_BACKOFF_MULTIPLIER)
            .andThen(WITH_EXPONENTIAL_MAX_WAIT_DURATION).accept(instance);
        properties.getInstances().put("backend", instance);

        assertThatCode(() -> properties.createRetryConfig("backend", new CompositeCustomizer<>(List.of())))
            .doesNotThrowAnyException();
    }

    @Test
    void nonStrict_orphanBackoffSettings_stillBuildConfig() {
        CommonRetryConfigurationProperties properties = new CommonRetryConfigurationProperties();
        CommonRetryConfigurationProperties.InstanceProperties instance = new CommonRetryConfigurationProperties.InstanceProperties();
        WITH_WAIT_DURATION.andThen(WITH_BACKOFF_MULTIPLIER).accept(instance);
        properties.getInstances().put("backend", instance);

        assertThat(properties.createRetryConfig("backend", new CompositeCustomizer<>(List.of()))).isNotNull();
    }

    private void assertStrictRejects(Consumer<CommonRetryConfigurationProperties.InstanceProperties> customizer, String expectedMessagePart) {
        CommonRetryConfigurationProperties properties = new CommonRetryConfigurationProperties();
        properties.setStrict(true);
        CommonRetryConfigurationProperties.InstanceProperties instance = new CommonRetryConfigurationProperties.InstanceProperties();
        customizer.accept(instance);
        properties.getInstances().put("backend", instance);

        assertThatThrownBy(() -> properties.createRetryConfig("backend", new CompositeCustomizer<>(List.of())))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining(expectedMessagePart);
    }

    @Test
    void nonStrict_problemOnSharedBaseConfig_isCountedOncePerNameNotOncePerInstance() {
        CommonRetryConfigurationProperties properties = new CommonRetryConfigurationProperties();
        CommonRetryConfigurationProperties.InstanceProperties base = new CommonRetryConfigurationProperties.InstanceProperties();
        WITH_WAIT_DURATION.andThen(WITH_BACKOFF_MULTIPLIER).accept(base); // multiplier without the flag
        properties.getConfigs().put("shared", base);
        for (String name : List.of("one", "two")) {
            CommonRetryConfigurationProperties.InstanceProperties instance = new CommonRetryConfigurationProperties.InstanceProperties();
            instance.setBaseConfig("shared");
            properties.getInstances().put(name, instance);
            properties.createRetryConfig(name, new CompositeCustomizer<>(List.of()));
        }

        List<RetryConfigDiagnostics.Entry> entries = new ArrayList<>();
        properties.diagnostics().addListener(entries::add);

        // "shared" is validated again for every instance that extends it, but counted once
        assertThat(entries).extracting(RetryConfigDiagnostics.Entry::name)
            .containsExactlyInAnyOrder("shared", "one", "two");
        assertThat(entries).allSatisfy(entry -> {
            assertThat(entry.problem()).isEqualTo(RetryConfigDiagnostics.Problem.ORPHAN_EXPONENTIAL_BACKOFF_SETTING);
            assertThat(entry.count()).isEqualTo(1);
        });
    }

    @SafeVarargs
    private void testCreateRetryConfig(Consumer<CommonRetryConfigurationProperties.InstanceProperties>... customizers) {
        String defaultConfigurationName = "default";
        String testConfigurationName = "test";

        CommonRetryConfigurationProperties properties = new CommonRetryConfigurationProperties();
        properties.getConfigs().put(defaultConfigurationName, new CommonRetryConfigurationProperties.InstanceProperties().setWaitDuration(Duration.ofSeconds(1)));

        CommonRetryConfigurationProperties.InstanceProperties instanceProperties = new CommonRetryConfigurationProperties.InstanceProperties().setBaseConfig(defaultConfigurationName);
        Arrays.stream(customizers).forEachOrdered(customizer -> customizer.accept(instanceProperties));
        properties.getInstances().put(testConfigurationName, instanceProperties);

        RetryConfig retryConfig = properties.createRetryConfig(testConfigurationName, new CompositeCustomizer<>(List.of()));

        assertThat(retryConfig).isNotNull(); // assert that retryConfig does not throw an exception
        assertThat(retryConfig.getIntervalFunction()).isNull();
        assertThat(retryConfig.getIntervalBiFunction()).isNotNull();
    }

}