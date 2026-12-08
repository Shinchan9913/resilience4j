/*
 * Copyright 2026
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.github.resilience4j.common.retry.monitoring;

import io.github.resilience4j.common.retry.monitoring.RetryConfigDiagnostics.Problem;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import static io.github.resilience4j.common.retry.monitoring.RetryConfigDiagnosticsMetrics.CONFIG_PROBLEMS;
import static io.github.resilience4j.common.retry.monitoring.RetryConfigDiagnosticsMetrics.UNCONFIGURED;
import static org.assertj.core.api.Assertions.assertThat;

class RetryConfigDiagnosticsMetricsTest {

    private final RetryConfigDiagnostics diagnostics = new RetryConfigDiagnostics();
    private final MeterRegistry meterRegistry = new SimpleMeterRegistry();

    @Test
    void shouldReplayCountsRecordedBeforeTheBinderWasAttached() {
        // this is the real startup order: the registry bean is built (and validated) first
        diagnostics.problem("backendA", Problem.BACKOFF_WITHOUT_WAIT_DURATION);
        diagnostics.unconfigured("typo");
        diagnostics.unconfigured("typo");

        new RetryConfigDiagnosticsMetrics(diagnostics).bindTo(meterRegistry);

        assertThat(meterRegistry.get(CONFIG_PROBLEMS)
            .tag("name", "backendA")
            .tag("problem", "backoff_without_wait_duration")
            .functionCounter().count()).isEqualTo(1);
        assertThat(meterRegistry.get(UNCONFIGURED).tag("name", "typo").functionCounter().count())
            .isEqualTo(2);
    }

    @Test
    void shouldPublishCountsRecordedAfterTheBinderWasAttached() {
        new RetryConfigDiagnosticsMetrics(diagnostics).bindTo(meterRegistry);
        assertThat(meterRegistry.find(UNCONFIGURED).meters()).isEmpty();

        diagnostics.unconfigured("late");
        assertThat(meterRegistry.get(UNCONFIGURED).tag("name", "late").functionCounter().count())
            .isEqualTo(1);

        // an existing series is read live, not re-registered
        diagnostics.unconfigured("late");
        assertThat(meterRegistry.get(UNCONFIGURED).tag("name", "late").functionCounter().count())
            .isEqualTo(2);
        assertThat(meterRegistry.find(UNCONFIGURED).meters()).hasSize(1);
    }

    @Test
    void shouldKeepProblemsSeparatePerNameAndProblem() {
        new RetryConfigDiagnosticsMetrics(diagnostics).bindTo(meterRegistry);

        diagnostics.problem("a", Problem.ORPHAN_RANDOMIZED_WAIT_SETTING);
        diagnostics.problem("a", Problem.ORPHAN_EXPONENTIAL_BACKOFF_SETTING);
        diagnostics.problem("b", Problem.ORPHAN_RANDOMIZED_WAIT_SETTING);

        assertThat(meterRegistry.find(CONFIG_PROBLEMS).meters()).hasSize(3);
    }
}
