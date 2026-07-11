package com.achlys20.LifeLog.controller;

import com.achlys20.LifeLog.dto.ExpenseStats;
import com.achlys20.LifeLog.dto.OverviewResponse;
import com.achlys20.LifeLog.entity.ExpenseDetail;
import com.achlys20.LifeLog.entity.JobDetail;
import com.achlys20.LifeLog.entity.JournalDetail;
import com.achlys20.LifeLog.entity.NoteDetail;
import com.achlys20.LifeLog.service.ExpenseService;
import com.achlys20.LifeLog.service.JobService;
import com.achlys20.LifeLog.service.JournalService;
import com.achlys20.LifeLog.service.NoteService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

// Read-only for now, deliberately — matches the build order's "read-only first"
// step. Create/edit/delete already exist via the Telegram commands; the dashboard
// doesn't need to duplicate them until there's an actual reason to (e.g. editing
// being genuinely easier with a mouse than typing "/edit ... :: field=value").
@RestController
@RequestMapping("/api")
public class DashboardApiController {

    private final ExpenseService expenseService;
    private final JournalService journalService;
    private final JobService jobService;
    private final NoteService noteService;

    public DashboardApiController(
            ExpenseService expenseService,
            JournalService journalService,
            JobService jobService,
            NoteService noteService
    ) {
        this.expenseService = expenseService;
        this.journalService = journalService;
        this.jobService = jobService;
        this.noteService = noteService;
    }

    @GetMapping("/overview")
    public OverviewResponse overview() {
        ExpenseStats stats = expenseService.getOverviewStats();
        long appsThisWeek = jobService.countAppliedSince(LocalDate.now().minusDays(7));
        long totalNotes = noteService.list(null).size();
        // streak is null until StreakState exists — frontend must handle this gracefully
        return new OverviewResponse(stats.spend(), stats.income(), stats.net(), appsThisWeek, totalNotes, null);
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

    @GetMapping("/notes")
    public List<NoteDetail> notes(@RequestParam(required = false) String subtype) {
        return noteService.list(subtype);
    }
}