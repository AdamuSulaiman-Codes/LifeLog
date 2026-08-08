package com.achlys20.LifeLog.entity;

public enum Domain {
    EXPENSE, // deprecated — no longer offered by the classifier, kept only so
    // existing historical rows still deserialize without breaking
    JOURNAL, JOB, NOTE, PRACTICE
}