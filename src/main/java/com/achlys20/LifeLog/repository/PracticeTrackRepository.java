package com.achlys20.LifeLog.repository;

import com.achlys20.LifeLog.entity.PracticeTrack;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PracticeTrackRepository extends JpaRepository<PracticeTrack, UUID> {
    Optional<PracticeTrack> findByActiveTrue();
    Optional<PracticeTrack> findByNameIgnoreCase(String name);
    List<PracticeTrack> findAllByOrderByCreatedAtDesc();
}