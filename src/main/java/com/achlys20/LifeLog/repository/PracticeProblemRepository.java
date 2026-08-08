package com.achlys20.LifeLog.repository;

import com.achlys20.LifeLog.entity.PracticeProblem;
import com.achlys20.LifeLog.entity.PracticeTrack;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PracticeProblemRepository extends JpaRepository<PracticeProblem, UUID> {
    Optional<PracticeProblem> findByTrackAndProblemNameIgnoreCase(PracticeTrack track, String problemName);
    List<PracticeProblem> findByTrackAndNextReviewDateLessThanEqual(PracticeTrack track, LocalDate date);
    List<PracticeProblem> findByTrack(PracticeTrack track);
}