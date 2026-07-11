package com.achlys20.LifeLog.repository;

import com.achlys20.LifeLog.entity.JournalDetail;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface JournalDetailRepository extends JpaRepository<JournalDetail, UUID> {
}
