package com.achlys20.LifeLog.repository;

import com.achlys20.LifeLog.entity.JobDetail;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface JobDetailRepository extends JpaRepository<JobDetail, UUID> {
}
