package com.achlys20.LifeLog.dto;

import java.math.BigDecimal;

public record OverviewResponse(
        BigDecimal spendThisMonth,
        BigDecimal incomeThisMonth,
        BigDecimal netThisMonth,
        long appsThisWeek,
        long totalNotes,
        int streak,
        boolean graceDayUsed
) {}