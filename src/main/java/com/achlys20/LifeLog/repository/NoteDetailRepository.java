package com.achlys20.LifeLog.repository;

import com.achlys20.LifeLog.entity.NoteDetail;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface NoteDetailRepository extends JpaRepository<NoteDetail, UUID> {
}
