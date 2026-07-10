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
import java.util.regex.Pattern;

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
    private final String trustKeyword;

    public IngestService(
            ClassificationService classificationService,
            EntryRepository entryRepository,
            ExpenseService expenseService,
            JournalService journalService,
            JobService jobService,
            NoteService noteService,
            TelegramSenderService telegramSenderService,
            @Value("${telegram.trust-keyword}") String trustKeyword
    ) {
        this.classificationService = classificationService;
        this.entryRepository = entryRepository;
        this.expenseService = expenseService;
        this.journalService = journalService;
        this.jobService = jobService;
        this.noteService = noteService;
        this.telegramSenderService = telegramSenderService;
        this.trustKeyword = trustKeyword;
    }

    // Design change from the confidence-threshold version: EVERY message now gets
    // a confirm step, unless the trust keyword is present. Confidence still
    // determines which domain we GUESS, but no longer decides whether to ask —
    // that decision is now 100% deterministic (keyword present or not), which is
    // more reliable than trusting the LLM's self-reported confidence number.
    public void processIncomingMessage(Long chatId, String text, Long telegramMessageId) {
        boolean trusted = containsTrustKeyword(text);
        String cleanedText = trusted ? stripTrustKeyword(text) : text;

        ClassificationResult result = classificationService.classify(cleanedText);
        // Fall back to NOTE if the classifier totally failed (domain == null) —
        // we still need *some* domain to pre-fill, even for the guess shown to the user.
        Domain guessedDomain = result.domain() != null ? result.domain() : Domain.NOTE;

        Entry entry = new Entry();
        entry.setDomain(guessedDomain);
        entry.setRawText(cleanedText);
        entry.setConfidence(result.confidence());
        entry.setTelegramMessageId(telegramMessageId);
        entry.setConfirmed(trusted);
        entry = entryRepository.save(entry);

        // Detail row is created immediately regardless of confirmed status — this
        // preserves the classifier's extracted fields (amount, category, etc.) so
        // they aren't lost while waiting for a button tap. If the user later picks
        // a different domain, switchDomain() below deletes this and creates a fresh
        // one for the corrected domain (with fallback fields, since we don't have
        // extracted fields for a domain the classifier didn't originally guess).
        createDetailFor(guessedDomain, entry, result.fields());

        if (trusted) {
            telegramSenderService.sendMessage(chatId, "✅ Logged as " + guessedDomain + " (trusted)");
        } else {
            telegramSenderService.sendGuessConfirm(chatId, entry.getId(), guessedDomain, cleanedText);
        }
    }

    public void confirmGuess(UUID entryId, Long chatId) {
        Entry entry = entryRepository.findById(entryId)
                .orElseThrow(() -> new IllegalStateException("Entry not found: " + entryId));
        entry.setConfirmed(true);
        entryRepository.save(entry);
        telegramSenderService.sendMessage(chatId, "✅ Confirmed as " + entry.getDomain());
    }

    public void switchDomain(UUID entryId, Domain newDomain, Long chatId) {
        Entry entry = entryRepository.findById(entryId)
                .orElseThrow(() -> new IllegalStateException("Entry not found: " + entryId));

        Domain oldDomain = entry.getDomain();
        deleteDetailFor(oldDomain, entryId);

        entry.setDomain(newDomain);
        entry.setConfirmed(true);
        entryRepository.save(entry);

        // No extracted fields for the corrected domain — falls back to raw text,
        // same limitation as before. Re-running extraction on correction is a
        // reasonable future upgrade, not needed now.
        createDetailFor(newDomain, entry, Map.of());

        telegramSenderService.sendMessage(chatId, "✅ Switched to " + newDomain);
    }

    public void cancelEntry(UUID entryId, Long chatId) {
        Entry entry = entryRepository.findById(entryId).orElse(null);
        if (entry == null) {
            telegramSenderService.sendMessage(chatId, "Nothing to cancel — already handled.");
            return;
        }
        deleteDetailFor(entry.getDomain(), entryId);
        entryRepository.delete(entry);
        telegramSenderService.sendMessage(chatId, "🚫 Discarded.");
    }

    private boolean containsTrustKeyword(String text) {
        return Pattern.compile(Pattern.quote(trustKeyword), Pattern.CASE_INSENSITIVE)
                .matcher(text).find();
    }

    private String stripTrustKeyword(String text) {
        return text.replaceAll("(?i)" + Pattern.quote(trustKeyword), "").trim();
    }

    private void createDetailFor(Domain domain, Entry entry, Map<String, Object> fields) {
        switch (domain) {
            case EXPENSE -> expenseService.createDetail(entry, fields);
            case JOURNAL -> journalService.createDetail(entry, fields);
            case JOB -> jobService.createDetail(entry, fields);
            case NOTE -> noteService.createDetail(entry, fields);
        }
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