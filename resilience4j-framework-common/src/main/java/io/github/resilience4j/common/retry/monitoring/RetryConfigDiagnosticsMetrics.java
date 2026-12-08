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

import io.github.resilience4j.micrometer.tagged.TagNames;
import io.micrometer.core.instrument.FunctionCounter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;

import static java.util.Objects.requireNonNull;

/**
 * A micrometer binder that exposes {@link RetryConfigDiagnostics} as counters:
 * <ul>
 * <li>{@value #UNCONFIGURED}, tagged with {@code name}</li>
 * <li>{@value #CONFIG_PROBLEMS}, tagged with {@code name} and {@code problem}</li>
 * </ul>
 */
public class RetryConfigDiagnosticsMetrics implements MeterBinder {

    public static final String UNCONFIGURED = "resilience4j.retry.unconfigured";
    public static final String CONFIG_PROBLEMS = "resilience4j.retry.config.problems";
    public static final String TAG_PROBLEM = "problem";

    private final RetryConfigDiagnostics diagnostics;

    public RetryConfigDiagnosticsMetrics(RetryConfigDiagnostics diagnostics) {
        this.diagnostics = requireNonNull(diagnostics);
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        diagnostics.addListener(entry -> register(registry, entry));
    }

    private void register(MeterRegistry registry, RetryConfigDiagnostics.Entry entry) {
        // The meter only holds a weak reference to the entry; the diagnostics map keeps it alive.
        // Registering an already registered id returns the existing meter, so replays are harmless.
        if (entry.kind() == RetryConfigDiagnostics.Kind.UNCONFIGURED) {
            FunctionCounter.builder(UNCONFIGURED, entry, RetryConfigDiagnostics.Entry::count)
                .description("The number of times a retry name was used that has no instance or "
                    + "config and therefore fell back to the default retry configuration")
                .tag(TagNames.NAME, entry.name())
                .register(registry);
        } else {
            FunctionCounter.builder(CONFIG_PROBLEMS, entry, RetryConfigDiagnostics.Entry::count)
                .description("The number of retry configuration problems that make a setting "
                    + "silently ineffective")
                .tag(TagNames.NAME, entry.name())
                .tag(TAG_PROBLEM, requireNonNull(entry.problem()).name().toLowerCase())
                .register(registry);
        }
    }
}
