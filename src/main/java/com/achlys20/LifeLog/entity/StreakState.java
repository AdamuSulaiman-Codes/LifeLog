package com.achlys20.LifeLog.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

// Single row, single user — id is always 1. No real PK generation strategy
// needed since there's exactly one of these ever.
@Entity
@Table(name = "streak_state")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class StreakState {

    @Id
    private Integer id;

    private int currentStreak;
    private LocalDate lastEntryDate;
    private boolean graceDayUsed;
}