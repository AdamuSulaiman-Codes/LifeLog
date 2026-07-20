package com.achlys20.LifeLog.repository;

import com.achlys20.LifeLog.entity.DigestSchedule;
import com.achlys20.LifeLog.entity.Importance;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DigestScheduleRepository extends JpaRepository<DigestSchedule, Importance> {
}