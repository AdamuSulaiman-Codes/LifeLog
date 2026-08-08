package com.achlys20.LifeLog.service;

import com.achlys20.LifeLog.entity.Entry;
import com.achlys20.LifeLog.entity.PracticeDetail;
import com.achlys20.LifeLog.entity.PracticeProblem;
import com.achlys20.LifeLog.entity.PracticeTrack;
import com.achlys20.LifeLog.repository.PracticeDetailRepository;
import com.achlys20.LifeLog.repository.PracticeProblemRepository;
import com.achlys20.LifeLog.repository.PracticeTrackRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class PracticeService {

    // The interval ladder itself — classic simplified spaced-repetition schedule.
    // Index = reviewStep. A struggle resets to index 0 (review again tomorrow);
    // a clean review advances one step, capped at the last entry.
    private static final int[] INTERVAL_DAYS = {1, 3, 7, 14, 30, 60};

    private final PracticeTrackRepository trackRepository;
    private final PracticeProblemRepository problemRepository;
    private final PracticeDetailRepository detailRepository;

    public PracticeService(
            PracticeTrackRepository trackRepository,
            PracticeProblemRepository problemRepository,
            PracticeDetailRepository detailRepository
    ) {
        this.trackRepository = trackRepository;
        this.problemRepository = problemRepository;
        this.detailRepository = detailRepository;
    }

    // --- Track management ---

    public String startTrack(String name) {
        trackRepository.findByActiveTrue().ifPresent(t -> {
            t.setActive(false);
            trackRepository.save(t);
        });

        PracticeTrack track = trackRepository.findByNameIgnoreCase(name).orElseGet(() -> {
            PracticeTrack fresh = new PracticeTrack();
            fresh.setName(name);
            fresh.setCreatedAt(Instant.now());
            return fresh;
        });
        track.setActive(true);
        trackRepository.save(track);
        return track.getName();
    }

    public String listTracks() {
        List<PracticeTrack> tracks = trackRepository.findAllByOrderByCreatedAtDesc();
        if (tracks.isEmpty()) return "No tracks yet. Start one with /track start <name>.";
        StringBuilder sb = new StringBuilder("📚 Tracks:\n\n");
        for (PracticeTrack t : tracks) {
            sb.append(t.isActive() ? "▶ " : "  ").append(t.getName()).append("\n");
        }
        return sb.toString();
    }

    public String listDue() {
        Optional<PracticeTrack> active = trackRepository.findByActiveTrue();
        if (active.isEmpty()) return "No active track. Start one with /track start <name>.";

        List<PracticeProblem> due = problemRepository
                .findByTrackAndNextReviewDateLessThanEqual(active.get(), LocalDate.now());

        if (due.isEmpty()) return "✅ Nothing due for review in " + active.get().getName() + " right now.";

        StringBuilder sb = new StringBuilder("📋 Due for review in " + active.get().getName() + ":\n\n");
        for (PracticeProblem p : due) {
            sb.append("• ").append(p.getProblemName())
                    .append(" (was due ").append(p.getNextReviewDate()).append(")\n");
        }
        return sb.toString();
    }

    // --- Called from IngestService.createDetailFor, same shape as the other
    // three domain services' createDetail methods ---

    public void createDetail(Entry entry, Map<String, Object> fields) {
        Object rawName = fields.get("problemName");
        String problemName = rawName != null ? rawName.toString() : entry.getRawText();

        PracticeDetail detail = new PracticeDetail();
        detail.setEntry(entry);
        detail.setProblemName(problemName);

        Optional<PracticeTrack> activeTrack = trackRepository.findByActiveTrue();
        if (activeTrack.isEmpty()) {
            // Log it anyway, but there's no track to schedule against yet —
            // the user needs to /track start something first.
            detail.setTrackName(null);
            detail.setNewProblem(true);
            detailRepository.save(detail);
            return;
        }

        PracticeTrack track = activeTrack.get();
        detail.setTrackName(track.getName());

        Optional<PracticeProblem> existing = problemRepository.findByTrackAndProblemNameIgnoreCase(track, problemName);
        boolean isNew = existing.isEmpty();
        detail.setNewProblem(isNew);
        detailRepository.save(detail);

        if (isNew) {
            PracticeProblem problem = new PracticeProblem();
            problem.setTrack(track);
            problem.setProblemName(problemName);
            problem.setReviewStep(0);
            problem.setTimesReviewed(1);
            problem.setLastReviewedDate(LocalDate.now());
            problem.setNextReviewDate(LocalDate.now().plusDays(INTERVAL_DAYS[0]));
            problemRepository.save(problem);
        }
        // If NOT new, deliberately do nothing to the schedule yet — that only
        // happens in applyReview() once we know whether it was easy or a struggle.
    }

    public void deleteDetail(UUID entryId) {
        detailRepository.deleteById(entryId);
        // Deliberately NOT touching PracticeProblem's schedule here — deleting
        // a log entry is about removing a mistaken/test message, not undoing
        // your actual review history and schedule.
    }

    public boolean isReviewEntry(UUID entryId) {
        return detailRepository.findById(entryId).map(d -> !d.isNewProblem()).orElse(false);
    }

    public String getProblemName(UUID entryId) {
        return detailRepository.findById(entryId)
                .map(PracticeDetail::getProblemName)
                .orElse("that problem");
    }

    // Called when the difficulty prompt (Easy / Struggled) gets answered.
    public PracticeProblem applyReview(UUID entryId, boolean struggled) {
        PracticeDetail detail = detailRepository.findById(entryId)
                .orElseThrow(() -> new IllegalStateException("No PracticeDetail for entry " + entryId));

        PracticeTrack track = trackRepository.findByNameIgnoreCase(detail.getTrackName())
                .orElseThrow(() -> new IllegalStateException("Track not found: " + detail.getTrackName()));

        PracticeProblem problem = problemRepository
                .findByTrackAndProblemNameIgnoreCase(track, detail.getProblemName())
                .orElseThrow(() -> new IllegalStateException("Problem not found: " + detail.getProblemName()));

        if (struggled) {
            problem.setReviewStep(0);
        } else {
            problem.setReviewStep(Math.min(problem.getReviewStep() + 1, INTERVAL_DAYS.length - 1));
        }
        problem.setTimesReviewed(problem.getTimesReviewed() + 1);
        problem.setLastReviewedDate(LocalDate.now());
        problem.setNextReviewDate(LocalDate.now().plusDays(INTERVAL_DAYS[problem.getReviewStep()]));
        problemRepository.save(problem);

        detail.setDifficulty(struggled ? com.achlys20.LifeLog.entity.Difficulty.STRUGGLED : com.achlys20.LifeLog.entity.Difficulty.EASY);
        detailRepository.save(detail);

        return problem;
    }
}