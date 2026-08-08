package com.achlys20.LifeLog.controller;

import com.achlys20.LifeLog.dto.DigestScheduleUpdateRequest;
import com.achlys20.LifeLog.entity.DigestSchedule;
import com.achlys20.LifeLog.entity.Importance;
import com.achlys20.LifeLog.repository.DigestScheduleRepository;
import org.springframework.web.bind.annotation.*;

import java.time.LocalTime;
import java.util.List;

// The first write endpoint on the dashboard API — deliberately narrow (schedule
// config only, not domain data), still behind the same ApiKeyAuthFilter as
// everything else under /api/**.
@RestController
@RequestMapping("/api/settings")
public class SettingsApiController {

    private final DigestScheduleRepository digestScheduleRepository;

    public SettingsApiController(DigestScheduleRepository digestScheduleRepository) {
        this.digestScheduleRepository = digestScheduleRepository;
    }

    @GetMapping("/digest-schedules")
    public List<DigestSchedule> getSchedules() {
        return digestScheduleRepository.findAll();
    }

    @PutMapping("/digest-schedules/{importance}")
    public DigestSchedule updateSchedule(
            @PathVariable Importance importance,
            @RequestBody DigestScheduleUpdateRequest request
    ) {
        DigestSchedule schedule = digestScheduleRepository.findById(importance)
                .orElseThrow(() -> new IllegalStateException("No schedule row for " + importance));

        schedule.setEnabled(request.enabled());
        schedule.setDaysOfWeek(String.join(",", request.daysOfWeek()));
        schedule.setTimeOfDay(LocalTime.parse(request.timeOfDay()));
        // Deliberately NOT touching lastSentDate here — changing the schedule
        // shouldn't affect what's already been sent, only what happens going forward.

        return digestScheduleRepository.save(schedule);
    }
}