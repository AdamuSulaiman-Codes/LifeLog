package com.achlys20.LifeLog.service;

import com.achlys20.LifeLog.entity.Domain;
import com.achlys20.LifeLog.entity.Entry;
import com.achlys20.LifeLog.entity.NoteDetail;
import com.achlys20.LifeLog.repository.NoteDetailRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class NoteDetailService {
    private final NoteDetailRepository noteDetailRepository;
    public void createNote(String rawText) {
        Entry entry = new Entry();

        entry.setDomain(Domain.NOTE);
        entry.setRawText(rawText);
        entry.setConfidence(1.0);

    }
}
