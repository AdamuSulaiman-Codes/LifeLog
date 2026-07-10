package com.achlys20.LifeLog.service;

import com.achlys20.LifeLog.entity.Domain;
import com.achlys20.LifeLog.entity.Entry;
import com.achlys20.LifeLog.repository.EntryRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ListService {

    private final EntryRepository entryRepository;
    private final TelegramSenderService telegramSenderService;

    public ListService(EntryRepository entryRepository, TelegramSenderService telegramSenderService) {
        this.entryRepository = entryRepository;
        this.telegramSenderService = telegramSenderService;
    }

    public void listRecent(Long chatId, String domainStr, int count) {
        Domain domain;
        try {
            domain = Domain.valueOf(domainStr.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            telegramSenderService.sendMessage(chatId,
                    "Unknown domain '" + domainStr + "'. Use one of: expense, journal, job, note.");
            return;
        }

        List<Entry> entries = entryRepository.findByDomainOrderByCreatedAtDesc(domain)
                .stream().limit(count).toList();

        if (entries.isEmpty()) {
            telegramSenderService.sendMessage(chatId, "No " + domain + " entries yet.");
            return;
        }

        StringBuilder sb = new StringBuilder("Last " + entries.size() + " " + domain + " entries:\n\n");
        for (Entry e : entries) {
            String preview = e.getRawText().length() > 50 ? e.getRawText().substring(0, 50) + "..." : e.getRawText();
            sb.append("• ").append(preview).append("\n");
        }

        telegramSenderService.sendMessage(chatId, sb.toString());
    }
}