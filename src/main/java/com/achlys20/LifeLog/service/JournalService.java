package com.achlys20.LifeLog.service;

import com.achlys20.LifeLog.entity.Entry;
import com.achlys20.LifeLog.entity.JournalDetail;
import com.achlys20.LifeLog.repository.JournalDetailRepository;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class JournalService {

    private final JournalDetailRepository journalDetailRepository;

    public JournalService(JournalDetailRepository journalDetailRepository) {
        this.journalDetailRepository = journalDetailRepository;
    }

    public void createDetail(Entry entry, Map<String, Object> fields) {
        JournalDetail detail = new JournalDetail();
        detail.setEntry(entry);
        // Fall back to the raw message text if the classifier didn't extract a
        // separate "body" — for journal entries these are almost always the same thing.
        Object body = fields.get("body");
        detail.setBody(body != null ? body.toString() : entry.getRawText());
        journalDetailRepository.save(detail);
    }
}