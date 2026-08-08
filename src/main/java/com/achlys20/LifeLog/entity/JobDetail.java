package com.achlys20.LifeLog.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "job_details")
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
public class JobDetail {

    @Id
    private UUID entryId;

    @MapsId
    @OneToOne
    @JoinColumn(name = "entry_id")
    private Entry entry;

    private String company;
    private String role;

    @Enumerated(EnumType.STRING)
    private JobStatus status;

    private LocalDate dateApplied;

    @Column(columnDefinition = "TEXT")
    private String notes;

    // When this application was last touched — by a manual /edit or /status,
    // or by the email monitor matching a new message. Drives the 30-day
    // ghosting rule: APPLIED + no update in 30 days → GHOSTED.
    private Instant lastUpdated;
}