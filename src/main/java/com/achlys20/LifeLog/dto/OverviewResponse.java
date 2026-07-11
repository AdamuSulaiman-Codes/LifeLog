package com.achlys20.LifeLog.dto;

import java.math.BigDecimal;

// streak is null for now — StreakState doesn't exist yet, that's the feature
// we deferred in favor of this dashboard. The frontend should handle a null
// streak gracefully (e.g. hide the card or show "—") rather than assume it's always present.
public record OverviewResponse(
        BigDecimal spendThisMonth,
        BigDecimal incomeThisMonth,
        BigDecimal netThisMonth,
        long appsThisWeek,
        long totalNotes,
        Integer streak
) {}