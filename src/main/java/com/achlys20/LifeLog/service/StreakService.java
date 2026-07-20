package com.achlys20.LifeLog.service;

import com.achlys20.LifeLog.entity.StreakState;
import com.achlys20.LifeLog.repository.StreakStateRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

@Service
public class StreakService {

    private static final Integer SINGLETON_ID = 1;

    private final StreakStateRepository streakStateRepository;

    public StreakService(StreakStateRepository streakStateRepository) {
        this.streakStateRepository = streakStateRepository;
    }

    // Called exactly once per NEW journal entry — from JournalService.createDetail,
    // not from updateFields. A correction to an existing entry's body shouldn't
    // bump the streak; only actually journaling on a given day should.
    public void recordJournalEntry(LocalDate entryDate) {
        StreakState state = streakStateRepository.findById(SINGLETON_ID)
                .orElseGet(() -> {
                    StreakState fresh = new StreakState();
                    fresh.setId(SINGLETON_ID);
                    fresh.setCurrentStreak(0);
                    fresh.setGraceDayUsed(false);
                    return fresh;
                });

        LocalDate last = state.getLastEntryDate();

        if (last == null) {
            // very first journal entry ever
            state.setCurrentStreak(1);
        } else if (entryDate.equals(last)) {
            // second entry same day — doesn't double-count, streak unchanged
        } else if (entryDate.equals(last.plusDays(1))) {
            // consecutive day — streak grows, and a fresh day resets the grace
            // allowance (you get one grace day PER active streak, not one ever)
            state.setCurrentStreak(state.getCurrentStreak() + 1);
            state.setGraceDayUsed(false);
        } else if (entryDate.equals(last.plusDays(2)) && !state.isGraceDayUsed()) {
            // exactly one day missed, and grace hasn't been spent yet this
            // streak — keep it alive, but the grace is now used up
            state.setCurrentStreak(state.getCurrentStreak() + 1);
            state.setGraceDayUsed(true);
        } else {
            // gap of 2+ days, or grace already spent — streak resets to 1
            state.setCurrentStreak(1);
            state.setGraceDayUsed(false);
        }

        state.setLastEntryDate(entryDate);
        streakStateRepository.save(state);
    }

    public StreakState getCurrentState() {
        return streakStateRepository.findById(SINGLETON_ID).orElse(null);
    }
}