package com.achlys20.LifeLog.service;

import com.achlys20.LifeLog.entity.Entry;
import com.achlys20.LifeLog.entity.JobDetail;
import com.achlys20.LifeLog.entity.JobStatus;
import com.achlys20.LifeLog.repository.JobDetailRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Map;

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

    // Defaults to APPLIED on any parse failure — reasonable, since a freshly logged
    // job entry is almost always "just applied," not any of the later statuses.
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