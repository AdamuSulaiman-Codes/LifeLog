package com.achlys20.LifeLog.scheduler;

import com.achlys20.LifeLog.entity.DigestSchedule;
import com.achlys20.LifeLog.entity.Entry;
import com.achlys20.LifeLog.entity.Importance;
import com.achlys20.LifeLog.repository.DigestScheduleRepository;
import com.achlys20.LifeLog.repository.EntryRepository;
import com.achlys20.LifeLog.service.TelegramSenderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

@Component
public class DigestScheduler {

    private static final Logger log = LoggerFactory.getLogger(DigestScheduler.class);

    private final DigestScheduleRepository digestScheduleRepository;
    private final EntryRepository entryRepository;
    private final TelegramSenderService telegramSenderService;
    private final Long allowedChatId;

    public DigestScheduler(
            DigestScheduleRepository digestScheduleRepository,
            EntryRepository entryRepository,
            TelegramSenderService telegramSenderService,
            @Value("${telegram.allowed-chat-id}") Long allowedChatId
    ) {
        this.digestScheduleRepository = digestScheduleRepository;
        this.entryRepository = entryRepository;
        this.telegramSenderService = telegramSenderService;
        this.allowedChatId = allowedChatId;
    }

    // Runs every 15 minutes. Each run, checks all 3 tiers: is today one of this
    // tier's configured days, is it past the configured time, and have we NOT
    // already sent today? All three true → send, then stamp lastSentDate so we
    // don't re-fire on the next check 15 minutes later.
    @Scheduled(fixedRate = 15 * 60 * 1000)
    public void checkSchedules() {
        LocalDate today = LocalDate.now();
        DayOfWeek todayDow = today.getDayOfWeek();
        LocalTime now = LocalTime.now();

        for (Importance tier : Importance.values()) {
            DigestSchedule schedule = digestScheduleRepository.findById(tier).orElse(null);
            if (schedule == null || !schedule.isEnabled()) continue;

            if (schedule.getDaysOfWeek() == null || !schedule.getDaysOfWeek().contains(todayDow.name())) continue;
            if (now.isBefore(schedule.getTimeOfDay())) continue;
            if (today.equals(schedule.getLastSentDate())) continue; // already sent today

            sendDigestForTier(tier, schedule, today);
        }
    }

    private void sendDigestForTier(Importance tier, DigestSchedule schedule, LocalDate today) {
        Instant since = schedule.getLastSentDate() != null
                ? schedule.getLastSentDate().atStartOfDay(ZoneId.systemDefault()).toInstant()
                : Instant.EPOCH;

        List<Entry> entries = entryRepository.findByImportanceAndCreatedAtAfter(tier, since);

        if (!entries.isEmpty()) {
            StringBuilder sb = new StringBuilder("📋 " + tier + " digest\n\n");
            for (Entry e : entries) {
                String preview = e.getRawText().length() > 50 ? e.getRawText().substring(0, 50) + "..." : e.getRawText();
                sb.append("• [").append(e.getDomain()).append("] ").append(preview).append("\n");
            }
            telegramSenderService.sendMessage(allowedChatId, sb.toString());
        } else {
            log.info("{} digest: nothing new since {}, skipping send but marking as checked", tier, since);
        }

        // Mark as sent regardless of whether there was content — otherwise an
        // empty digest day would cause the check above to keep re-evaluating
        // (harmlessly, but pointlessly) every 15 minutes for the rest of the day.
        schedule.setLastSentDate(today);
        digestScheduleRepository.save(schedule);
    }
}