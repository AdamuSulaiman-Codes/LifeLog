package com.achlys20.LifeLog.repository;

import com.achlys20.LifeLog.entity.Entry;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EntryRepository extends JpaRepository<Entry, Long> {
}
