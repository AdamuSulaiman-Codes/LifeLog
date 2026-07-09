package com.achlys20.LifeLog.service;

import com.achlys20.LifeLog.dto.ClassificationResult;
import com.achlys20.LifeLog.entity.Domain;
import com.achlys20.LifeLog.entity.Entry;
import com.achlys20.LifeLog.repository.EntryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;

@Service
public class IngestService {

    private static final Logger log = LoggerFactory.getLogger(IngestService.class);

    private final ClassificationService classificationService;
    private final EntryRepository entryRepository;
    private final ExpenseService expenseService;
    private final JournalService journalService;
    private final JobService jobService;
    private final NoteService noteService;
    private final TelegramSenderService telegramSenderService;
    private final double confidenceThreshold;

    public IngestService(
            ClassificationService classificationService,
            EntryRepository entryRepository,
            ExpenseService expenseService,
            JournalService journalService,
            JobService jobService,
            NoteService noteService,
            TelegramSenderService telegramSenderService,
            @Value("${groq.confidence-threshold}") double confidenceThreshold
    ) {
        this.classificationService = classificationService;
        this.entryRepository = entryRepository;
        this.expenseService = expenseService;
        this.journalService = journalService;
        this.jobService = jobService;
        this.noteService = noteService;
        this.telegramSenderService = telegramSenderService;
        this.confidenceThreshold = confidenceThreshold;
    }

    public void processIncomingMessage(Long chatId, String text, Long telegramMessageId) {
        ClassificationResult result = classificationService.classify(text);

        boolean confidentEnough = result.domain() != null && result.confidence() >= confidenceThreshold;

        if (confidentEnough) {
            Entry entry = new Entry();
            entry.setDomain(result.domain());
            entry.setRawText(text);
            entry.setConfidence(result.confidence());
            entry.setTelegramMessageId(telegramMessageId);
            entry = entryRepository.save(entry);

            createDetailFor(result.domain(), entry, result.fields());

            telegramSenderService.sendMessage(chatId,
                    "✅ Logged as " + result.domain() + " (confidence " + result.confidence() + ")");
        } else {
            Entry entry = new Entry();
            entry.setDomain(null);
            entry.setRawText(text);
            entry.setConfidence(result.confidence());
            entry.setTelegramMessageId(telegramMessageId);
            entry = entryRepository.save(entry);

            telegramSenderService.sendInlineConfirm(chatId, entry.getId(), text);
        }
    }

    public void confirmClassification(UUID entryId, Domain chosenDomain, Long chatId) {
        Entry entry = entryRepository.findById(entryId)
                .orElseThrow(() -> new IllegalStateException("Entry not found: " + entryId));

        entry.setDomain(chosenDomain);
        entry.setConfidence(1.0);
        entryRepository.save(entry);

        createDetailFor(chosenDomain, entry, Map.of());

        telegramSenderService.sendMessage(chatId, "✅ Corrected and logged as " + chosenDomain);
    }

    // Only deletes if the entry is still unclassified — guards against a stale/duplicate
    // Cancel tap arriving after the entry was already confirmed through a different
    // button press (slow network, accidental double-tap, etc.). An already-classified
    // entry has a real detail row backing it; silently deleting it would be a real bug,
    // not just a cosmetic one.
    public void cancelEntry(UUID entryId, Long chatId) {
        Entry entry = entryRepository.findById(entryId).orElse(null);

        if (entry == null) {
            telegramSenderService.sendMessage(chatId, "Nothing to cancel — already handled.");
            return;
        }

        if (entry.getDomain() != null) {
            log.warn("Cancel requested for already-classified entry {}, ignoring", entryId);
            telegramSenderService.sendMessage(chatId, "Too late — that one's already logged as " + entry.getDomain() + ".");
            return;
        }

        entryRepository.delete(entry);
        telegramSenderService.sendMessage(chatId, "🚫 Discarded.");
    }

    private void createDetailFor(Domain domain, Entry entry, Map<String, Object> fields) {
        switch (domain) {
            case EXPENSE -> expenseService.createDetail(entry, fields);
            case JOURNAL -> journalService.createDetail(entry, fields);
            case JOB -> jobService.createDetail(entry, fields);
            case NOTE -> noteService.createDetail(entry, fields);
        }
    }
}