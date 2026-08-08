package com.achlys20.LifeLog.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

// The one-row-per-message audit record — same shared-PK-with-Entry pattern
// as ExpenseDetail/JournalDetail/JobDetail/NoteDetail. This is what /delete,
// /list, /edit already know how to work with. The actual spaced-repetition
// math lives on PracticeProblem, referenced here by name+track rather than
// a hard FK, since this row is immutable history and the problem's schedule
// keeps changing after this row is written.
@Entity
@Table(name = "practice_details")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PracticeDetail {

    @Id
    private UUID entryId;

    @OneToOne
    @MapsId
    @JoinColumn(name = "entry_id")
    private Entry entry;

    private String problemName;
    private String trackName;
    private boolean newProblem; // true = first solve, false = a review

    @Enumerated(EnumType.STRING)
    private Difficulty difficulty; // null until a review's difficulty prompt is answered
}