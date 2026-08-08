package com.achlys20.LifeLog.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.UUID;

// This is the ONGOING SCHEDULING STATE for one problem — deliberately NOT
// tied 1:1 to a single Entry the way Expense/Journal/Job/Note details are.
// A problem gets touched by many messages over weeks (first solve, then
// repeated reviews) — this table holds the current state; PracticeDetail
// (below) holds the one-row-per-message audit trail.
@Entity
@Table(name = "practice_problems")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PracticeProblem {

    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne
    @JoinColumn(name = "track_id")
    private PracticeTrack track;

    private String problemName;

    // Index into the interval ladder [1, 3, 7, 14, 30, 60] days.
    // Advances by 1 on a successful review, resets to 0 on a struggle.
    private int reviewStep;

    private LocalDate lastReviewedDate;
    private LocalDate nextReviewDate;
    private int timesReviewed;
}