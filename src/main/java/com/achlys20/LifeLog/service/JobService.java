package com.achlys20.LifeLog.service;

import com.achlys20.LifeLog.entity.Entry;
import com.achlys20.LifeLog.entity.JobDetail;
import com.achlys20.LifeLog.entity.JobStatus;
import com.achlys20.LifeLog.repository.JobDetailRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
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
        detail.setLastUpdated(Instant.now());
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
        detail.setLastUpdated(Instant.now());
        jobDetailRepository.save(detail);
    }

    public boolean updateStatus(UUID entryId, String newStatus) {
        JobDetail detail = jobDetailRepository.findById(entryId).orElse(null);
        if (detail == null) return false;
        try {
            detail.setStatus(JobStatus.valueOf(newStatus.trim().toUpperCase()));
            detail.setLastUpdated(Instant.now());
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

    // Case-insensitive company match for the email monitor. Newest first so the
    // caller can pick the most recent application for that company.
    public List<JobDetail> findByCompany(String company) {
        if (company == null || company.isBlank()) return List.of();
        return listAll().stream()
                .filter(j -> j.getCompany() != null && j.getCompany().equalsIgnoreCase(company.trim()))
                .sorted(Comparator.comparing(JobDetail::getLastUpdated, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    // The 30-day ghosting rule: any application still in APPLIED whose last
    // touch is older than the cutoff gets bumped to GHOSTED. Returns the
    // affected rows so the scheduler can notify. Non-destructive to other
    // statuses — INTERVIEW/OFFER/REJECTED/GHOSTED are left alone.
    public List<JobDetail> markStaleAsGhosted(LocalDate cutoff) {
        List<JobDetail> stale = listAll().stream()
                .filter(j -> j.getStatus() == JobStatus.APPLIED)
                .filter(j -> effectiveLastUpdated(j).atZone(ZoneId.systemDefault()).toLocalDate().isBefore(cutoff))
                .toList();

        for (JobDetail job : stale) {
            job.setStatus(JobStatus.GHOSTED);
            job.setLastUpdated(Instant.now());
            jobDetailRepository.save(job);
        }
        return stale;
    }

    // lastUpdated is the source of truth; older rows (or auto-created ones)
    // fall back to dateApplied, then to when the underlying entry was created.
    private Instant effectiveLastUpdated(JobDetail job) {
        if (job.getLastUpdated() != null) return job.getLastUpdated();
        if (job.getDateApplied() != null) return job.getDateApplied().atStartOfDay(ZoneId.systemDefault()).toInstant();
        if (job.getEntry() != null && job.getEntry().getCreatedAt() != null) return job.getEntry().getCreatedAt();
        return Instant.EPOCH;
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