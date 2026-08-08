package com.achlys20.LifeLog.dto;

// Structured output of the email classifier. status is one of the JobStatus
// enum names (APPLIED/INTERVIEW/OFFER/REJECTED) or null when the email is job-
// related but carries no actionable status (e.g. a generic HR intro).
public record EmailClassificationResult(
        boolean jobRelated,
        String company,
        String role,
        String status,
        double confidence
) {
    public static EmailClassificationResult notJobRelated() {
        return new EmailClassificationResult(false, null, null, null, 0.0);
    }
}
