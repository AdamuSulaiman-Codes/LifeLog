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
    private final TelegramFileService telegramFileService;
    private final CloudinaryService cloudinaryService;
    private final String trustKeyword;

    public IngestService(
            ClassificationService classificationService,
            EntryRepository entryRepository,
            ExpenseService expenseService,
            JournalService journalService,
            JobService jobService,
            NoteService noteService,
            TelegramSenderService telegramSenderService,
            TelegramFileService telegramFileService,
            CloudinaryService cloudinaryService,
            @Value("${telegram.trust-keyword}") String trustKeyword
    ) {
        this.classificationService = classificationService;
        this.entryRepository = entryRepository;
        this.expenseService = expenseService;
        this.journalService = journalService;
        this.jobService = jobService;
        this.noteService = noteService;
        this.telegramSenderService = telegramSenderService;
        this.telegramFileService = telegramFileService;
        this.cloudinaryService = cloudinaryService;
        this.trustKeyword = trustKeyword;
    }

    public void processIncomingMessage(Long chatId, String text, Long telegramMessageId) {
        boolean trusted = containsTrustKeyword(text);
        String cleanedText = trusted ? stripTrustKeyword(text) : text;

        ClassificationResult result = classificationService.classify(cleanedText);
        Domain guessedDomain = result.domain() != null ? result.domain() : Domain.NOTE;

        Entry entry = new Entry();
        entry.setDomain(guessedDomain);
        entry.setRawText(cleanedText);
        entry.setConfidence(result.confidence());
        entry.setTelegramMessageId(telegramMessageId);
        entry.setConfirmed(trusted);
        entry = entryRepository.save(entry);

        createDetailFor(guessedDomain, entry, result.fields());

        if (trusted) {
            telegramSenderService.sendMessage(chatId, "✅ Logged as " + guessedDomain + " (trusted)");
        } else {
            telegramSenderService.sendGuessConfirm(chatId, entry.getId(), guessedDomain, cleanedText);
        }
    }

    // Signature simplified from the Supabase version — no more contentType/fileExtension
    // params. Cloudinary's "resource_type: auto" (in CloudinaryService) figures out the
    // file type itself, and public_id doesn't need an extension the way a Supabase
    // storage path did. Less for the caller (the controller) to compute and pass in.
    public void processIncomingAttachment(Long chatId, String fileId, String caption, Long telegramMessageId) {
        String text = (caption != null && !caption.isBlank()) ? caption : "[attachment]";
        boolean trusted = containsTrustKeyword(text);
        String cleanedText = trusted ? stripTrustKeyword(text) : text;

        Entry entry = new Entry();
        entry.setDomain(Domain.NOTE);
        entry.setRawText(cleanedText);
        entry.setConfidence(1.0);
        entry.setTelegramMessageId(telegramMessageId);
        entry.setConfirmed(trusted);
        entry = entryRepository.save(entry);

        noteService.createDetail(entry, Map.of("subtype", "misc", "body", cleanedText));

        byte[] fileBytes = telegramFileService.downloadFile(fileId);
        String url = cloudinaryService.upload(fileBytes, entry.getId().toString());
        noteService.attachFile(entry.getId(), url);

        if (trusted) {
            telegramSenderService.sendMessage(chatId, "✅ Logged as NOTE with attachment (trusted)");
        } else {
            telegramSenderService.sendGuessConfirm(chatId, entry.getId(), Domain.NOTE, cleanedText);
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