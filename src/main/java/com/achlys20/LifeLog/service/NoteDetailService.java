package com.achlys20.LifeLog.service;

import com.achlys20.LifeLog.entity.Domain;
import com.achlys20.LifeLog.entity.Entry;
import com.achlys20.LifeLog.entity.NoteDetail;
import com.achlys20.LifeLog.entity.NoteSubtype;
import com.achlys20.LifeLog.repository.EntryRepository;
import com.achlys20.LifeLog.repository.NoteDetailRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class NoteDetailService {
    private final NoteDetailRepository noteDetailRepository;
    private final EntryRepository entryRepository;

    public Entry saveAsNote(String rawText, Long telegramMessageId) {
        Entry entry = new Entry();
        entry.setDomain(Domain.NOTE);
        entry.setRawText(rawText);
        entry.setConfidence(1.0);
        entry.setTelegramMessageId(telegramMessageId);
        entry = entryRepository.save(entry);

        NoteDetail detail = new NoteDetail();
        detail.setEntry(entry);
        detail.setSubtype(NoteSubtype.MISC);
        detail.setBody(rawText);
        noteDetailRepository.save(detail);

        return entry;
    }
}
