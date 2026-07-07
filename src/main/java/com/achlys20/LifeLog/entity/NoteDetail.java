package com.achlys20.LifeLog.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "note_details")
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
public class NoteDetail {

    @Id
    private UUID entryId;

    @MapsId
    @OneToOne
    @JoinColumn(name = "entry_id")
    private Entry entry;

    @Enumerated(EnumType.STRING)
    private NoteSubtype subtype;

    @Column(columnDefinition = "TEXT")
    private String body;

    private String attachmentUrl;

    private Instant snoozeUntil;
}