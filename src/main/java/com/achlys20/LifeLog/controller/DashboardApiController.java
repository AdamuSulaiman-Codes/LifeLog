package com.achlys20.LifeLog.controller;

import com.achlys20.LifeLog.dto.ExpenseStats;
import com.achlys20.LifeLog.dto.JobStatusUpdateRequest;
import com.achlys20.LifeLog.dto.OverviewResponse;
import com.achlys20.LifeLog.entity.ExpenseDetail;
import com.achlys20.LifeLog.entity.JobDetail;
import com.achlys20.LifeLog.entity.JournalDetail;
import com.achlys20.LifeLog.entity.NoteDetail;
import com.achlys20.LifeLog.entity.StreakState;
import com.achlys20.LifeLog.service.ExpenseService;
import com.achlys20.LifeLog.service.JobService;
import com.achlys20.LifeLog.service.JournalService;
import com.achlys20.LifeLog.service.NoteService;
import com.achlys20.LifeLog.service.StreakService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class DashboardApiController {

    private final ExpenseService expenseService;
    private final JournalService journalService;
    private final JobService jobService;
    private final NoteService noteService;
    private final StreakService streakService;

    public DashboardApiController(
            ExpenseService expenseService,
            JournalService journalService,
            JobService jobService,
            NoteService noteService,
            StreakService streakService
    ) {
        this.expenseService = expenseService;
        this.journalService = journalService;
        this.jobService = jobService;
        this.noteService = noteService;
        this.streakService = streakService;
    }

    @GetMapping("/overview")
    public OverviewResponse overview() {
        ExpenseStats stats = expenseService.getOverviewStats();
        long appsThisWeek = jobService.countAppliedSince(LocalDate.now().minusDays(7));
        long totalNotes = noteService.list(null).size();

        StreakState streakState = streakService.getCurrentState();
        int streak = streakState != null ? streakState.getCurrentStreak() : 0;
        boolean grace = streakState != null && streakState.isGraceDayUsed();

        return new OverviewResponse(stats.spend(), stats.income(), stats.net(), appsThisWeek, totalNotes, streak, grace);
    }

    @GetMapping("/expenses")
    public List<ExpenseDetail> expenses(
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String category
    ) {
        LocalDate fromDate = from != null ? LocalDate.parse(from) : null;
        LocalDate toDate = to != null ? LocalDate.parse(to) : null;
        return expenseService.list(fromDate, toDate, category);
    }

    @GetMapping("/expenses/summary")
    public Map<String, BigDecimal> expenseSummary(@RequestParam(required = false) String month) {
        YearMonth ym = month != null ? YearMonth.parse(month) : YearMonth.now();
        return expenseService.getCategoryBreakdown(ym);
    }

    @GetMapping("/journal")
    public List<JournalDetail> journal(@RequestParam(required = false) String search) {
        return journalService.search(search);
    }

    @GetMapping("/jobs")
    public List<JobDetail> jobs() {
        return jobService.listAll();
    }

    // Second write endpoint on the dashboard (after Settings) — needed for
    // drag-and-drop status changes on the Job Tracker board. Reuses the same
    // updateStatus(...) method the /status chat command already calls.
    @PatchMapping("/jobs/{entryId}/status")
    public ResponseEntity<Void> updateJobStatus(@PathVariable UUID entryId, @RequestBody JobStatusUpdateRequest request) {
        boolean ok = jobService.updateStatus(entryId, request.status());
        return ok ? ResponseEntity.ok().build() : ResponseEntity.badRequest().build();
    }

    @GetMapping("/notes")
    public List<NoteDetail> notes(@RequestParam(required = false) String subtype) {
        return noteService.list(subtype);
    }
}