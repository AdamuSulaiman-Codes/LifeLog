package com.achlys20.LifeLog.service;

import com.achlys20.LifeLog.entity.Domain;
import com.achlys20.LifeLog.entity.Entry;
import com.achlys20.LifeLog.entity.Importance;
import com.achlys20.LifeLog.repository.EntryRepository;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@Service
public class EditService {

    private final EntryRepository entryRepository;
    private final TelegramSenderService telegramSenderService;
    private final ExpenseService expenseService;
    private final JournalService journalService;
    private final JobService jobService;
    private final NoteService noteService;

    public EditService(
            EntryRepository entryRepository,
            TelegramSenderService telegramSenderService,
            ExpenseService expenseService,
            JournalService journalService,
            JobService jobService,
            NoteService noteService
    ) {
        this.entryRepository = entryRepository;
        this.telegramSenderService = telegramSenderService;
        this.expenseService = expenseService;
        this.journalService = journalService;
        this.jobService = jobService;
        this.noteService = noteService;
    }

    public void editMostRecentMatch(Long chatId, String searchTerm, Map<String, String> updates) {
        Optional<Entry> match = entryRepository
                .findByRawTextContainingIgnoreCaseOrderByCreatedAtDesc(searchTerm)
                .stream().findFirst();

        if (match.isEmpty()) {
            telegramSenderService.sendMessage(chatId, "No entry found matching \"" + searchTerm + "\".");
            return;
        }

        Entry entry = match.get();

        // "importance" lives on Entry itself, not any domain's detail table —
        // pull it out and handle it separately before dispatching whatever's
        // left to the domain-specific service. A copy of the map, not mutating
        // the caller's original, since the controller may reuse it in logs.
        Map<String, String> remaining = new HashMap<>(updates);
        String importanceValue = remaining.remove("importance");
        if (importanceValue != null) {
            try {
                entry.setImportance(Importance.valueOf(importanceValue.trim().toUpperCase()));
                entryRepository.save(entry);
            } catch (IllegalArgumentException e) {
                telegramSenderService.sendMessage(chatId,
                        "Unrecognized importance '" + importanceValue + "'. Use: high, normal, low.");
                return;
            }
        }

        if (!remaining.isEmpty()) {
            applyUpdates(entry, remaining);
        }

        telegramSenderService.sendMessage(chatId, "✏️ Updated: " + entry.getRawText());
    }

    public void updateJobStatus(Long chatId, String searchTerm, String newStatus) {
        Optional<Entry> match = entryRepository
                .findByRawTextContainingIgnoreCaseOrderByCreatedAtDesc(searchTerm)
                .stream()
                .filter(e -> e.getDomain() == Domain.JOB)
                .findFirst();

        if (match.isEmpty()) {
            telegramSenderService.sendMessage(chatId, "No job entry found matching \"" + searchTerm + "\".");
            return;
        }

        boolean ok = jobService.updateStatus(match.get().getId(), newStatus);
        if (ok) {
            telegramSenderService.sendMessage(chatId, "✅ Status updated to " + newStatus.toUpperCase());
        } else {
            telegramSenderService.sendMessage(chatId,
                    "Unrecognized status '" + newStatus + "'. Use: applied, interview, rejected, offer, ghosted.");
        }
    }

    private void applyUpdates(Entry entry, Map<String, String> updates) {
        switch (entry.getDomain()) {
            case EXPENSE -> expenseService.updateFields(entry.getId(), updates);
            case JOURNAL -> journalService.updateFields(entry.getId(), updates);
            case JOB -> jobService.updateFields(entry.getId(), updates);
            case NOTE -> noteService.updateFields(entry.getId(), updates);
        }
    }
}