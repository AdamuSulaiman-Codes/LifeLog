package com.achlys20.LifeLog.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

// A named curriculum you're working through, e.g. "Blind 75". Exactly one
// track is "active" at a time — new practice logs default to it, so you
// don't have to name the track on every single message.
@Entity
@Table(name = "practice_tracks")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PracticeTrack {

    @Id
    @GeneratedValue
    private UUID id;

    private String name;
    private boolean active;
    private Instant createdAt;
}