package com.achlys20.LifeLog.dto;

import java.util.List;

public record DigestScheduleUpdateRequest(
        boolean enabled,
        List<String> daysOfWeek, // e.g. ["MON", "WED", "FRI"]
        String timeOfDay          // "HH:mm", e.g. "08:00"
) {}