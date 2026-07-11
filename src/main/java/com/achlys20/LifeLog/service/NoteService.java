package com.achlys20.LifeLog.service;

import com.achlys20.LifeLog.entity.Entry;
import com.achlys20.LifeLog.entity.NoteDetail;
import com.achlys20.LifeLog.entity.NoteSubtype;
import com.achlys20.LifeLog.repository.NoteDetailRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class NoteService {

    private final NoteDetailRepository noteDetailRepository;

    public NoteService(NoteDetailRepository noteDetailRepository) {
        this.noteDetailRepository = noteDetailRepository;
    }

    public void createDetail(Entry entry, Map<String, Object> fields) {
        NoteDetail detail = new NoteDetail();
        detail.setEntry(entry);
        detail.setSubtype(parseSubtype(fields.get("subtype")));
        Object body = fields.get("body");
        detail.setBody(body != null ? body.toString() : entry.getRawText());
        noteDetailRepository.save(detail);
    }

    public void updateFields(UUID entryId, Map<String, String> updates) {
        NoteDetail detail = noteDetailRepository.findById(entryId)
                .orElseThrow(() -> new IllegalStateException("No NoteDetail for entry " + entryId));
        if (updates.containsKey("body")) detail.setBody(updates.get("body"));
        if (updates.containsKey("subtype")) {
            try {
                detail.setSubtype(NoteSubtype.valueOf(updates.get("subtype").trim().toUpperCase()));
            } catch (IllegalArgumentException ignored) { }
        }
        noteDetailRepository.save(detail);
    }

    public void attachFile(UUID entryId, String storagePath) {
        NoteDetail detail = noteDetailRepository.findById(entryId)
                .orElseThrow(() -> new IllegalStateException("No NoteDetail for entry " + entryId));
        detail.setAttachmentUrl(storagePath);
        noteDetailRepository.save(detail);
    }

    public void deleteDetail(UUID entryId) {
        noteDetailRepository.deleteById(entryId);
    }

    public List<NoteDetail> list(String subtypeFilter) {
        List<NoteDetail> all = noteDetailRepository.findAll();
        if (subtypeFilter == null) return all;
        try {
            NoteSubtype subtype = NoteSubtype.valueOf(subtypeFilter.trim().toUpperCase());
            return all.stream().filter(n -> n.getSubtype() == subtype).toList();
        } catch (IllegalArgumentException e) {
            return all;
        }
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