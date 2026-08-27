package com.beelive.rag_eval.model;


import java.util.Objects;

public record MetricResult(
        String metricName,
        double score,
        String reason,
        boolean passed
) {
    public MetricResult {
        Objects.requireNonNull(metricName, "Metric name must not be null");
        Objects.requireNonNull(reason, "Reason must not be null");
    }
}
