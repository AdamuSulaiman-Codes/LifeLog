package com.achlys20.LifeLog.service;

import com.achlys20.LifeLog.entity.Domain;
import com.achlys20.LifeLog.entity.Entry;
import com.achlys20.LifeLog.repository.EntryRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class DeleteService {

    private final EntryRepository entryRepository;
    private final TelegramSenderService telegramSenderService;
    private final ExpenseService expenseService;
    private final JournalService journalService;
    private final JobService jobService;
    private final NoteService noteService;

    public DeleteService(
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

    public void searchAndPresent(Long chatId, String searchTerm) {
        List<Entry> matches = entryRepository
                .findByRawTextContainingIgnoreCaseOrderByCreatedAtDesc(searchTerm)
                .stream().limit(5).toList();

        if (matches.isEmpty()) {
            telegramSenderService.sendMessage(chatId, "No entries found matching \"" + searchTerm + "\".");
            return;
        }

        telegramSenderService.sendDeleteCandidates(chatId, matches);
    }

    public void deleteEntry(UUID entryId, Long chatId) {
        Entry entry = entryRepository.findById(entryId).orElse(null);
        if (entry == null) {
            telegramSenderService.sendMessage(chatId, "Already gone — nothing to delete.");
            return;
        }
        deleteDetailFor(entry.getDomain(), entryId);
        entryRepository.delete(entry);
        telegramSenderService.sendMessage(chatId, "🗑️ Deleted.");
    }

    private void deleteDetailFor(Domain domain, UUID entryId) {
        switch (domain) {
            case EXPENSE -> expenseService.deleteDetail(entryId);
            case JOURNAL -> journalService.deleteDetail(entryId);
            case JOB -> jobService.deleteDetail(entryId);
            case NOTE -> noteService.deleteDetail(entryId);
        }
    }
}