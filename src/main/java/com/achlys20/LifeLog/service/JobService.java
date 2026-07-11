package com.achlys20.LifeLog.service;

import com.achlys20.LifeLog.entity.Entry;
import com.achlys20.LifeLog.entity.JobDetail;
import com.achlys20.LifeLog.entity.JobStatus;
import com.achlys20.LifeLog.repository.JobDetailRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class JobService {

    private static final Logger log = LoggerFactory.getLogger(JobService.class);

    private final JobDetailRepository jobDetailRepository;

    public JobService(JobDetailRepository jobDetailRepository) {
        this.jobDetailRepository = jobDetailRepository;
    }

    public void createDetail(Entry entry, Map<String, Object> fields) {
        JobDetail detail = new JobDetail();
        detail.setEntry(entry);
        detail.setCompany(str(fields, "company", "Unknown"));
        detail.setRole(str(fields, "role", "Unknown"));
        detail.setStatus(parseStatus(fields.get("status")));
        detail.setDateApplied(LocalDate.now());
        jobDetailRepository.save(detail);
    }

    public void updateFields(UUID entryId, Map<String, String> updates) {
        JobDetail detail = jobDetailRepository.findById(entryId)
                .orElseThrow(() -> new IllegalStateException("No JobDetail for entry " + entryId));
        if (updates.containsKey("company")) detail.setCompany(updates.get("company"));
        if (updates.containsKey("role")) detail.setRole(updates.get("role"));
        if (updates.containsKey("status")) {
            try {
                detail.setStatus(JobStatus.valueOf(updates.get("status").trim().toUpperCase()));
            } catch (IllegalArgumentException ignored) { }
        }
        if (updates.containsKey("notes")) detail.setNotes(updates.get("notes"));
        jobDetailRepository.save(detail);
    }

    public boolean updateStatus(UUID entryId, String newStatus) {
        JobDetail detail = jobDetailRepository.findById(entryId).orElse(null);
        if (detail == null) return false;
        try {
            detail.setStatus(JobStatus.valueOf(newStatus.trim().toUpperCase()));
            jobDetailRepository.save(detail);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public void deleteDetail(UUID entryId) {
        jobDetailRepository.deleteById(entryId);
    }

    public List<JobDetail> listAll() {
        return jobDetailRepository.findAll();
    }

    public long countAppliedSince(LocalDate since) {
        return jobDetailRepository.findAll().stream()
                .filter(j -> j.getDateApplied() != null && !j.getDateApplied().isBefore(since))
                .count();
    }

    private JobStatus parseStatus(Object raw) {
        if (raw == null) return JobStatus.APPLIED;
        try {
            return JobStatus.valueOf(raw.toString().trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            log.warn("Unrecognized job status '{}', defaulting to APPLIED", raw);
            return JobStatus.APPLIED;
        }
    }

    private String str(Map<String, Object> fields, String key, String fallback) {
        Object val = fields.get(key);
        return val != null ? val.toString() : fallback;
    }
}