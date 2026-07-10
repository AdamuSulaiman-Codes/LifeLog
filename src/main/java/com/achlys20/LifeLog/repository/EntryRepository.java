package com.achlys20.LifeLog.repository;

import com.achlys20.LifeLog.entity.Domain;
import com.achlys20.LifeLog.entity.Entry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EntryRepository extends JpaRepository<Entry, UUID> {

    List<Entry> findByRawTextContainingIgnoreCaseOrderByCreatedAtDesc(String term);

    List<Entry> findByDomainOrderByCreatedAtDesc(Domain domain);
}