package com.achlys20.LifeLog.service;

import com.achlys20.LifeLog.entity.Entry;
import com.achlys20.LifeLog.entity.JournalDetail;
import com.achlys20.LifeLog.repository.JournalDetailRepository;
import org.springframework.stereotype.Service;

import java.util.List;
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

    // Simple in-memory substring search — fine at this volume. A real tsvector
    // full-text index (mentioned in the SRD) only pays off at much higher row counts.
    public List<JournalDetail> search(String query) {
        List<JournalDetail> all = journalDetailRepository.findAll();
        if (query == null || query.isBlank()) return all;
        String lower = query.toLowerCase();
        return all.stream()
                .filter(j -> j.getBody() != null && j.getBody().toLowerCase().contains(lower))
                .toList();
    }
}