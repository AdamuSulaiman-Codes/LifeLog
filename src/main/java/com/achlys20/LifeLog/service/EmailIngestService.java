package com.achlys20.LifeLog.service;

import com.achlys20.LifeLog.dto.EmailClassificationResult;
import com.achlys20.LifeLog.dto.EmailMessage;
import com.achlys20.LifeLog.entity.Domain;
import com.achlys20.LifeLog.entity.Entry;
import com.achlys20.LifeLog.entity.Importance;
import com.achlys20.LifeLog.entity.JobDetail;
import com.achlys20.LifeLog.entity.JobStatus;
import com.achlys20.LifeLog.repository.EntryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@Service
public class EmailIngestService {

    private static final Logger log = LoggerFactory.getLogger(EmailIngestService.class);

    // Cheap gate before spending a Groq call — and the FIRST gate in the scan.
    // Decides from the subject + sender ONLY whether an email could be about a
    // job application, so non-job email is never even fetched/opened by the bot.
    private static final Pattern SUBJECT_JOB_KEYWORDS = Pattern.compile(
            "(?i)\\b(application|applied|applicant|apply|interview|offer|rejection|rejected|"
                    + "unfortunately|not moving forward|recruiter|hiring|position|resume|cv|"
                    + "talent|career|role|job|candidate|seeker|status|opportunity)\\b"
    );

    private static final Pattern ATS_SENDERS = Pattern.compile(
            "(?i)(greenhouse|lever|workday|smartrecruiters|linkedin|indeed|"
                    + "glassdoor|bamboohr|icims|ashby|homerun|pinpoint|jobylon|workable|breezy)"
    );

    // Guard rail against downgrades: OFFER > INTERVIEW > REJECTED/GHOSTED > APPLIED.
    // The email monitor may only move a job UP this ladder (or onto REJECTED from
    // GHOSTED, since a real rejection beats an assumption).
    private static final Map<JobStatus, Integer> PRECEDENCE = Map.of(
            JobStatus.APPLIED, 1,
            JobStatus.GHOSTED, 2,
            JobStatus.REJECTED, 2,
            JobStatus.INTERVIEW, 3,
            JobStatus.OFFER, 4
    );

    private final MailClientService mailClientService;
    private final ClassificationService classificationService;
    private final JobService jobService;
    private final EntryRepository entryRepository;
    private final TelegramSenderService telegramSenderService;
    private final Long allowedChatId;
    private final double confidenceThreshold;

    public EmailIngestService(
            MailClientService mailClientService,
            ClassificationService classificationService,
            JobService jobService,
            EntryRepository entryRepository,
            TelegramSenderService telegramSenderService,
            @Value("${telegram.allowed-chat-id}") Long allowedChatId,
            @Value("${groq.confidence-threshold}") double confidenceThreshold
    ) {
        this.mailClientService = mailClientService;
        this.classificationService = classificationService;
        this.jobService = jobService;
        this.entryRepository = entryRepository;
        this.telegramSenderService = telegramSenderService;
        this.allowedChatId = allowedChatId;
        this.confidenceThreshold = confidenceThreshold;
    }

    // Entry point, called by the scheduler every poll interval.
    //
    // Two-stage scan so non-job email stays completely untouched:
    //   Stage 1 — list unseen emails (subject + sender only, no body).
    //   Stage 2 — only for emails whose subject/sender looks job-related, fetch
    //             that one body and classify it. Only acted-on emails are marked
    //             read; everything else is left exactly as the user left it.
    public void processNewEmails() {
        List<EmailMessage> emails = mailClientService.fetchRecentUnseen();
        if (emails.isEmpty()) return;

        List<Long> actedOn = new ArrayList<>();
        for (EmailMessage email : emails) {
            if (!looksJobLike(email)) continue;

            // Stage 2: this one passed the subject/sender gate — now read it.
            String body = mailClientService.fetchBody(email.uid());
            EmailClassificationResult result =
                    classificationService.classifyEmail(email.from(), email.subject(), body);

            if (!result.jobRelated()) {
                log.debug("Subject looked job-like but body isn't ('{}') — leaving unread", email.subject());
                continue;
            }
            if (result.confidence() < confidenceThreshold) {
                log.info("Low confidence ({}) for email '{}' — leaving unread", result.confidence(), email.subject());
                continue;
            }

            handleJobEmail(email, result);
            actedOn.add(email.uid());
        }

        mailClientService.markSeen(actedOn);
    }

    // Called from the "✅ Add it" button on an unknown-company prompt.
    public void addJobFromEmail(Long chatId, String company, String role, String status) {
        Entry entry = new Entry();
        entry.setDomain(Domain.JOB);
        entry.setRawText("Logged from email: " + company + (isBlank(role) ? "" : " — " + role));
        entry.setConfidence(1.0);
        entry.setConfirmed(true);
        entry.setImportance(Importance.NORMAL);
        entry = entryRepository.save(entry);

        String statusVal = isBlank(status) ? "applied" : status;
        jobService.createDetail(entry, Map.of(
                "company", company,
                "role", isBlank(role) ? "Unknown" : role,
                "status", statusVal
        ));
        telegramSenderService.sendMessage(chatId,
                "✅ Logged " + company + (isBlank(role) ? "" : " (" + role + ")") + " as " + statusVal.toUpperCase());
    }

    private void handleJobEmail(EmailMessage email, EmailClassificationResult result) {
        String company = normalizeCompany(result.company());
        if (company == null) company = guessCompanyFromSender(email.from());
        if (company == null) {
            log.warn("Could not determine company for email '{}' — skipping", email.subject());
            return;
        }

        List<JobDetail> matches = jobService.findByCompany(company);
        if (matches.isEmpty()) {
            telegramSenderService.sendUnknownCompanyPrompt(allowedChatId, company, result.role(), result.status());
            return;
        }

        JobDetail target = pickBestMatch(matches, result.role());
        JobStatus next = parseStatus(result.status());
        JobStatus current = target.getStatus();

        if (next == null) {
            // Job-related but nothing actionable (e.g. HR intro) — no status change,
            // but still mark read so it isn't re-classified every poll.
            return;
        }
        if (next == current) return;

        if (!shouldApply(current, next)) {
            telegramSenderService.sendMessage(allowedChatId,
                    "📧 Email about " + company + " suggests " + next + ", but it's already " + current + " — left unchanged.");
            return;
        }

        boolean ok = jobService.updateStatus(target.getEntryId(), next.name());
        if (ok) {
            telegramSenderService.sendAutoStatusChange(
                    allowedChatId, target.getEntryId(), company, target.getRole(), current, next, email.subject());
        }
    }

    // The subject/sender gate. Nothing else — no body peek, no Groq call. If an
    // email doesn't look like a job from its title and sender, the bot never
    // touches it.
    private boolean looksJobLike(EmailMessage email) {
        String subject = email.subject() != null ? email.subject() : "";
        String from = email.from() != null ? email.from() : "";
        return SUBJECT_JOB_KEYWORDS.matcher(subject).find() || ATS_SENDERS.matcher(from).find();
    }

    // Match the email's company to a logged application. Prefer a role match as a
    // tiebreaker, otherwise the most recently touched application for that company.
    private JobDetail pickBestMatch(List<JobDetail> matches, String role) {
        if (!isBlank(role)) {
            String lower = role.toLowerCase();
            for (JobDetail job : matches) {
                if (job.getRole() != null) {
                    String jobRole = job.getRole().toLowerCase();
                    if (jobRole.equals(lower) || jobRole.contains(lower) || lower.contains(jobRole)) return job;
                }
            }
        }
        return matches.get(0);
    }

    private boolean shouldApply(JobStatus current, JobStatus next) {
        if (current == null) return true;
        if (next == JobStatus.REJECTED && current == JobStatus.GHOSTED) return true;
        return PRECEDENCE.getOrDefault(next, 0) >= PRECEDENCE.getOrDefault(current, 0);
    }

    private JobStatus parseStatus(String status) {
        if (isBlank(status)) return null;
        try {
            return JobStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private String normalizeCompany(String company) {
        if (isBlank(company)) return null;
        String cleaned = company.trim();
        // Drop ATS trailing noise like "Flutterwave (via Greenhouse)".
        if (cleaned.contains(" via ")) cleaned = cleaned.substring(0, cleaned.indexOf(" via ")).trim();
        return cleaned;
    }

    // Fallback: derive a company name from the sender address, e.g.
    // "no-reply@stripe.com" → "Stripe".
    private String guessCompanyFromSender(String from) {
        if (isBlank(from)) return null;
        int lt = from.lastIndexOf('<');
        int gt = from.lastIndexOf('>');
        String address = (lt >= 0 && gt > lt) ? from.substring(lt + 1, gt) : from;
        String domain = address.substring(address.lastIndexOf('@') + 1);
        String host = domain.split("\\.")[0];
        if (host.isEmpty()) return null;
        return host.substring(0, 1).toUpperCase() + host.substring(1);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
