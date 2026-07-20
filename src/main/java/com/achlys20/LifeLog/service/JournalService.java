package com.achlys20.LifeLog.service;

import com.achlys20.LifeLog.entity.Entry;
import com.achlys20.LifeLog.entity.JournalDetail;
import com.achlys20.LifeLog.repository.JournalDetailRepository;
import org.springframework.stereotype.Service;

import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class JournalService {

    private final JournalDetailRepository journalDetailRepository;
    private final StreakService streakService;

    public JournalService(JournalDetailRepository journalDetailRepository, StreakService streakService) {
        this.journalDetailRepository = journalDetailRepository;
        this.streakService = streakService;
    }

    public void createDetail(Entry entry, Map<String, Object> fields) {
        JournalDetail detail = new JournalDetail();
        detail.setEntry(entry);
        Object body = fields.get("body");
        detail.setBody(body != null ? body.toString() : entry.getRawText());
        journalDetailRepository.save(detail);

        // Uses the Entry's actual creation date, not "now" — matters if this
        // detail is being created via switchDomain() correcting an earlier
        // misclassified entry days later. The streak should credit the day the
        // entry was originally made, not the day someone got around to fixing it.
        var entryDate = entry.getCreatedAt().atZone(ZoneId.systemDefault()).toLocalDate();
        streakService.recordJournalEntry(entryDate);
    }

    public void updateFields(UUID entryId, Map<String, String> updates) {
        JournalDetail detail = journalDetailRepository.findById(entryId)
                .orElseThrow(() -> new IllegalStateException("No JournalDetail for entry " + entryId));
        if (updates.containsKey("body")) detail.setBody(updates.get("body"));
        journalDetailRepository.save(detail);
        // Deliberately NOT touching the streak here — editing an existing entry's
        // text isn't the same as journaling on a new day.
    }

    public void deleteDetail(UUID entryId) {
        journalDetailRepository.deleteById(entryId);
    }

    public List<JournalDetail> search(String query) {
        List<JournalDetail> all = journalDetailRepository.findAll();
        if (query == null || query.isBlank()) return all;
        String lower = query.toLowerCase();
        return all.stream()
                .filter(j -> j.getBody() != null && j.getBody().toLowerCase().contains(lower))
                .toList();
    }
}