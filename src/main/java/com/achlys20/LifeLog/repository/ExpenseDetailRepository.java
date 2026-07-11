package com.achlys20.LifeLog.repository;

import com.achlys20.LifeLog.entity.ExpenseDetail;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ExpenseDetailRepository extends JpaRepository<ExpenseDetail, UUID> {
}
