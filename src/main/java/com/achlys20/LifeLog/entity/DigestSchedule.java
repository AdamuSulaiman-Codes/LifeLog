package com.achlys20.LifeLog.entity;

import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalTime;

// One row per importance tier — HIGH, NORMAL, LOW. Importance itself is the
// primary key since there are exactly 3 of these, ever, seeded once at startup.
@Entity
@Table(name = "digest_schedules")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class DigestSchedule {

    @Id
    @Enumerated(EnumType.STRING)
    private Importance importance;

    private boolean enabled;

    // Comma-separated day names, e.g. "MON,WED,FRI" — parsed against
    // java.time.DayOfWeek.name() when the scheduler checks it. A simple string
    // column instead of a join table; fine at "3 rows, ever" scale.
    private String daysOfWeek;

    private LocalTime timeOfDay;

    // Tracks the last date this tier's digest actually fired, so the scheduler
    // (which runs every 15 min) doesn't send the same day's digest repeatedly.
    private LocalDate lastSentDate;
}