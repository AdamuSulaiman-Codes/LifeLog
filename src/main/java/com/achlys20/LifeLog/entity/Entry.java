package com.achlys20.LifeLog.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;


import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "entries")
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
public class Entry {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    private Domain domain;

    @Column(columnDefinition = "TEXT")
    private String rawText;

    private Double confidence;

    private Long telegramMessageId;

    @CreationTimestamp
    private Instant createdAt;

    private boolean confirmed;

    private Importance importance;
}

