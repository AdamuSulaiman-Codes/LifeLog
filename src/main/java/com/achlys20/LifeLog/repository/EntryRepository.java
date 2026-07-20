package com.achlys20.LifeLog.repository;

import com.achlys20.LifeLog.entity.Domain;
import com.achlys20.LifeLog.entity.Entry;
import com.achlys20.LifeLog.entity.Importance;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface EntryRepository extends JpaRepository<Entry, UUID> {

    List<Entry> findByRawTextContainingIgnoreCaseOrderByCreatedAtDesc(String term);

    List<Entry> findByDomainOrderByCreatedAtDesc(Domain domain);

    // Used by the digest scheduler — "everything of this importance since the
    // last time this tier's digest fired."
    List<Entry> findByImportanceAndCreatedAtAfter(Importance importance, Instant after);
}