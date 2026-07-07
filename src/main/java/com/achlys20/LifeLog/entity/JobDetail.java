package com.achlys20.LifeLog.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "job_details")
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
public class JobDetail {
    @Id @MapsId @OneToOne @JoinColumn(name = "entry_id")
    private Entry entry;
    private UUID entryId;

    private String company;
    private String role;

    @Enumerated(EnumType.STRING)
    private JobStatus status;         // APPLIED, INTERVIEW, REJECTED, OFFER, GHOSTED

    private LocalDate dateApplied;

    @Column(columnDefinition = "TEXT")
    private String notes;
}
