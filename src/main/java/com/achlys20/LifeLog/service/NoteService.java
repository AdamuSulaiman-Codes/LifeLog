package com.achlys20.LifeLog.service;

import com.achlys20.LifeLog.entity.Entry;
import com.achlys20.LifeLog.entity.NoteDetail;
import com.achlys20.LifeLog.entity.NoteSubtype;
import com.achlys20.LifeLog.repository.NoteDetailRepository;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class NoteService {

    private final NoteDetailRepository noteDetailRepository;

    public NoteService(NoteDetailRepository noteDetailRepository) {
        this.noteDetailRepository = noteDetailRepository;
    }

    // Note the shape change from before: this used to also create the Entry itself
    // (saveAsNote). Now IngestService owns Entry creation for all four domains in one
    // place, and this method only builds the NoteDetail half — same pattern as
    // ExpenseService/JournalService/JobService.createDetail(...).
    public void createDetail(Entry entry, Map<String, Object> fields) {
        NoteDetail detail = new NoteDetail();
        detail.setEntry(entry);
        detail.setSubtype(parseSubtype(fields.get("subtype")));
        Object body = fields.get("body");
        detail.setBody(body != null ? body.toString() : entry.getRawText());
        noteDetailRepository.save(detail);
    }

    private NoteSubtype parseSubtype(Object raw) {
        if (raw == null) return NoteSubtype.MISC;
        try {
            return NoteSubtype.valueOf(raw.toString().trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return NoteSubtype.MISC;
        }
    }
}