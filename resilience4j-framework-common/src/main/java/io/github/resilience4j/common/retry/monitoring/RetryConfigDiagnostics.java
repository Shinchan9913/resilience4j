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

import io.github.resilience4j.core.lang.Nullable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Consumer;

/**
 * In-memory tally of retry configuration issues. Problems are detected while the retry registry is
 * being created, which is before a metrics registry is available, so the counts are kept here and
 * published later by {@link RetryConfigDiagnosticsMetrics}.
 */
public class RetryConfigDiagnostics {

    /**
     * Configuration problems that make a retry setting silently ineffective. The enum name is used
     * as a metric tag, so the set of values must stay small and stable.
     */
    public enum Problem {
        BACKOFF_WITHOUT_WAIT_DURATION(
            "enableExponentialBackoff/enableRandomizedWait require waitDuration to be set on the "
                + "same instance or config; it is not inherited from baseConfig, so the backoff "
                + "settings are ignored"),
        ORPHAN_EXPONENTIAL_BACKOFF_SETTING(
            "exponentialBackoffMultiplier/exponentialMaxWaitDuration are ignored unless "
                + "enableExponentialBackoff is true"),
        ORPHAN_RANDOMIZED_WAIT_SETTING(
            "randomizedWaitFactor is ignored unless enableRandomizedWait is true"),
        INTERVAL_FUNCTION_OVERRIDES_BACKOFF(
            "intervalBiFunction overrides enableExponentialBackoff/enableRandomizedWait, "
                + "which are ignored");

        private final String description;

        Problem(String description) {
            this.description = description;
        }

        public String description() {
            return description;
        }
    }

    public enum Kind {
        /**
         * A retry name was used that has neither an instance nor a config.
         */
        UNCONFIGURED,
        /**
         * A retry instance or config contains a {@link Problem}.
         */
        CONFIG_PROBLEM
    }

    /**
     * One counted series, identified by kind, retry name and (for config problems) the problem.
     */
    public static final class Entry {

        private final Kind kind;
        private final String name;
        @Nullable
        private final Problem problem;
        private final LongAdder count = new LongAdder();

        private Entry(Kind kind, String name, @Nullable Problem problem) {
            this.kind = kind;
            this.name = name;
            this.problem = problem;
        }

        public Kind kind() {
            return kind;
        }

        public String name() {
            return name;
        }

        @Nullable
        public Problem problem() {
            return problem;
        }

        public long count() {
            return count.sum();
        }
    }

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();
    private final List<Consumer<Entry>> listeners = new CopyOnWriteArrayList<>();

    /**
     * Records that {@code name} was resolved without any matching configuration.
     */
    public void unconfigured(String name) {
        entry(Kind.UNCONFIGURED, name, null).count.increment();
    }

    /**
     * Records a configuration problem for the retry instance or config {@code name}.
     */
    public void problem(String name, Problem problem) {
        entry(Kind.CONFIG_PROBLEM, name, problem).count.increment();
    }

    /**
     * Registers a listener that is called once per series, including series that already exist.
     * A series may be delivered twice if it is created while the listener is being added, so
     * listeners must be idempotent.
     */
    public void addListener(Consumer<Entry> listener) {
        listeners.add(listener);
        entries.values().forEach(listener);
    }

    private Entry entry(Kind kind, String name, @Nullable Problem problem) {
        String key = kind + "|" + name + "|" + problem;
        Entry existing = entries.get(key);
        if (existing != null) {
            return existing;
        }
        Entry created = new Entry(kind, name, problem);
        existing = entries.putIfAbsent(key, created);
        if (existing != null) {
            return existing;
        }
        listeners.forEach(listener -> listener.accept(created));
        return created;
    }
}
