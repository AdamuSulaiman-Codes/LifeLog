package com.achlys20.LifeLog.config;

import com.achlys20.LifeLog.entity.DigestSchedule;
import com.achlys20.LifeLog.entity.Importance;
import com.achlys20.LifeLog.repository.DigestScheduleRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.time.LocalTime;

// Ensures the 3 fixed schedule rows exist. Defaults to DISABLED — you should
// deliberately turn each tier on via the Settings page once you've picked
// actual days/times, not get digests firing on defaults you never chose.
@Component
public class DigestScheduleSeeder implements CommandLineRunner {

    private final DigestScheduleRepository repository;

    public DigestScheduleSeeder(DigestScheduleRepository repository) {
        this.repository = repository;
    }

    @Override
    public void run(String... args) {
        for (Importance tier : Importance.values()) {
            if (repository.existsById(tier)) continue;
            DigestSchedule schedule = new DigestSchedule();
            schedule.setImportance(tier);
            schedule.setEnabled(false);
            schedule.setDaysOfWeek("MON,TUE,WED,THU,FRI,SAT,SUN");
            schedule.setTimeOfDay(LocalTime.of(8, 0));
            schedule.setLastSentDate(null);
            repository.save(schedule);
        }
    }
}