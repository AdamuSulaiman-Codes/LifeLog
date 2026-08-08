package com.achlys20.LifeLog.controller;

import com.achlys20.LifeLog.entity.PracticeProblem;
import com.achlys20.LifeLog.entity.PracticeTrack;
import com.achlys20.LifeLog.repository.PracticeProblemRepository;
import com.achlys20.LifeLog.repository.PracticeTrackRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/practice")
public class PracticeApiController {

    private final PracticeTrackRepository trackRepository;
    private final PracticeProblemRepository problemRepository;

    public PracticeApiController(PracticeTrackRepository trackRepository, PracticeProblemRepository problemRepository) {
        this.trackRepository = trackRepository;
        this.problemRepository = problemRepository;
    }

    @GetMapping("/tracks")
    public List<PracticeTrack> tracks() {
        return trackRepository.findAllByOrderByCreatedAtDesc();
    }

    @GetMapping("/problems")
    public List<PracticeProblem> problems() {
        return trackRepository.findByActiveTrue()
                .map(problemRepository::findByTrack)
                .orElse(List.of());
    }

    @GetMapping("/due")
    public List<PracticeProblem> due() {
        return trackRepository.findByActiveTrue()
                .map(track -> problemRepository.findByTrackAndNextReviewDateLessThanEqual(track, LocalDate.now()))
                .orElse(List.of());
    }
}