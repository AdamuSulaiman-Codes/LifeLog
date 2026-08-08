package com.achlys20.LifeLog.repository;

import com.achlys20.LifeLog.entity.PracticeDetail;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface PracticeDetailRepository extends JpaRepository<PracticeDetail, UUID> {
}