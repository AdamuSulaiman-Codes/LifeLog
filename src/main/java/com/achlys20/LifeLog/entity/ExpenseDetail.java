package com.achlys20.LifeLog.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "expense_details")
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
public class ExpenseDetail {
    @Id
    private UUID entryId;             // shared PK, FK to entries.id (one-to-one)

    @MapsId
    @OneToOne
    @JoinColumn(name = "entry_id")
    private Entry entry;

    private BigDecimal amount;
    private String category;
    private String merchant;
    private LocalDate date;
    private boolean autoMatched;      // QOL-4 indicator, drives the "auto-matched" badge in the UI
}