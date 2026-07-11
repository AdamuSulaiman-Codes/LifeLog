package com.achlys20.LifeLog.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Entity
@Table(name = "journal_details")
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
public class JournalDetail {

    @Id
    private UUID entryId;

    @MapsId
    @OneToOne
    @JoinColumn(name = "entry_id")
    private Entry entry;

    @Column(columnDefinition = "TEXT")
    private String body;
}