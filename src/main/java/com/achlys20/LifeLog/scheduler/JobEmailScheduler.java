package com.achlys20.LifeLog.scheduler;

import com.achlys20.LifeLog.entity.JobDetail;
import com.achlys20.LifeLog.service.EmailIngestService;
import com.achlys20.LifeLog.service.JobService;
import com.achlys20.LifeLog.service.TelegramSenderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

@Component
public class JobEmailScheduler {

    private static final Logger log = LoggerFactory.getLogger(JobEmailScheduler.class);

    private final EmailIngestService emailIngestService;
    private final JobService jobService;
    private final TelegramSenderService telegramSenderService;
    private final Long allowedChatId;
    private final int ghostAfterDays;

    public JobEmailScheduler(
            EmailIngestService emailIngestService,
            JobService jobService,
            TelegramSenderService telegramSenderService,
            @Value("${telegram.allowed-chat-id}") Long allowedChatId,
            @Value("${job.ghost-after-days}") int ghostAfterDays
    ) {
        this.emailIngestService = emailIngestService;
        this.jobService = jobService;
        this.telegramSenderService = telegramSenderService;
        this.allowedChatId = allowedChatId;
        this.ghostAfterDays = ghostAfterDays;
    }

    // The email monitor — polls Gmail every poll interval and auto-updates job
    // statuses from whatever came in.
    @Scheduled(fixedRateString = "${job.email.poll-interval-ms}")
    public void pollJobEmails() {
        try {
            emailIngestService.processNewEmails();
        } catch (Exception e) {
            log.error("Email poll failed: {}", e.getMessage(), e);
        }
    }

    // The 30-day rule, once a day: APPLIED jobs that haven't been touched since
    // the cutoff become GHOSTED. No email involved — pure staleness sweep.
    @Scheduled(cron = "${job.ghost-scan-cron}")
    public void scanForGhostedJobs() {
        LocalDate cutoff = LocalDate.now().minusDays(ghostAfterDays);
        List<JobDetail> ghosted = jobService.markStaleAsGhosted(cutoff);

        if (ghosted.isEmpty()) return;

        StringBuilder sb = new StringBuilder("👻 Auto-ghosted " + ghosted.size() + " application(s) with no update in " + ghostAfterDays + " days:\n\n");
        for (JobDetail job : ghosted) {
            sb.append("• ").append(job.getCompany())
                    .append(job.getRole() != null && !job.getRole().isBlank() ? " (" + job.getRole() + ")" : "")
                    .append("\n");
        }
        sb.append("\nTap /status to revive any that were still alive.");
        telegramSenderService.sendMessage(allowedChatId, sb.toString());

        log.info("Ghost scan: {} job(s) marked GHOSTED", ghosted.size());
    }
}
