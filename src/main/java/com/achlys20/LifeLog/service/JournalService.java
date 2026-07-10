package com.achlys20.LifeLog.service;

import com.achlys20.LifeLog.entity.Entry;
import com.achlys20.LifeLog.entity.JournalDetail;
import com.achlys20.LifeLog.repository.JournalDetailRepository;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;

@Service
public class JournalService {

    private final JournalDetailRepository journalDetailRepository;

    public JournalService(JournalDetailRepository journalDetailRepository) {
        this.journalDetailRepository = journalDetailRepository;
    }

    public void createDetail(Entry entry, Map<String, Object> fields) {
        JournalDetail detail = new JournalDetail();
        detail.setEntry(entry);
        Object body = fields.get("body");
        detail.setBody(body != null ? body.toString() : entry.getRawText());
        journalDetailRepository.save(detail);
    }

    public void updateFields(UUID entryId, Map<String, String> updates) {
        JournalDetail detail = journalDetailRepository.findById(entryId)
                .orElseThrow(() -> new IllegalStateException("No JournalDetail for entry " + entryId));
        if (updates.containsKey("body")) detail.setBody(updates.get("body"));
        journalDetailRepository.save(detail);
    }

    public void deleteDetail(UUID entryId) {
        journalDetailRepository.deleteById(entryId);
    }
}