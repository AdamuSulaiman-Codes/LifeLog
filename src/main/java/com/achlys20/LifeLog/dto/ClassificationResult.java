package com.achlys20.LifeLog.dto;

import com.achlys20.LifeLog.entity.Domain;

import java.util.Map;

public record ClassificationResult(
        Domain domain,
        double confidence,
        Map<String, Object> fields
) {
    public static ClassificationResult lowConfidenceFallback() {
        return new ClassificationResult(null, 0.0, Map.of());
    }
}