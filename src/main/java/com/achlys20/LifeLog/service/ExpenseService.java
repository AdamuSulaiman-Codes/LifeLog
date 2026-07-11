package com.achlys20.LifeLog.service;

import com.achlys20.LifeLog.dto.ExpenseStats;
import com.achlys20.LifeLog.entity.Entry;
import com.achlys20.LifeLog.entity.ExpenseDetail;
import com.achlys20.LifeLog.repository.ExpenseDetailRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ExpenseService {

    private final ExpenseDetailRepository expenseDetailRepository;

    public ExpenseService(ExpenseDetailRepository expenseDetailRepository) {
        this.expenseDetailRepository = expenseDetailRepository;
    }

    public void createDetail(Entry entry, Map<String, Object> fields) {
        ExpenseDetail detail = new ExpenseDetail();
        detail.setEntry(entry);
        detail.setAmount(parseAmount(fields.get("amount")));
        detail.setCategory(str(fields, "category", "Misc"));
        detail.setMerchant(str(fields, "merchant", null));
        detail.setDate(LocalDate.now());
        expenseDetailRepository.save(detail);
    }

    public void updateFields(UUID entryId, Map<String, String> updates) {
        ExpenseDetail detail = expenseDetailRepository.findById(entryId)
                .orElseThrow(() -> new IllegalStateException("No ExpenseDetail for entry " + entryId));
        if (updates.containsKey("amount")) {
            try {
                detail.setAmount(new BigDecimal(updates.get("amount")));
            } catch (NumberFormatException ignored) { }
        }
        if (updates.containsKey("category")) detail.setCategory(updates.get("category"));
        if (updates.containsKey("merchant")) detail.setMerchant(updates.get("merchant"));
        expenseDetailRepository.save(detail);
    }

    public void deleteDetail(UUID entryId) {
        expenseDetailRepository.deleteById(entryId);
    }

    // --- Dashboard read methods, added for the REST API ---

    // Positive amount = spend, negative = income (per the convention we agreed on
    // when "got paid from a job" had nowhere else to go).
    public ExpenseStats getOverviewStats() {
        LocalDate now = LocalDate.now();
        var thisMonth = expenseDetailRepository.findAll().stream()
                .filter(e -> e.getDate() != null
                        && e.getDate().getMonth() == now.getMonth()
                        && e.getDate().getYear() == now.getYear())
                .toList();

        BigDecimal spend = thisMonth.stream()
                .map(ExpenseDetail::getAmount)
                .filter(a -> a.signum() > 0)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal income = thisMonth.stream()
                .map(ExpenseDetail::getAmount)
                .filter(a -> a.signum() < 0)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .abs();

        return new ExpenseStats(spend, income, spend.subtract(income));
    }

    public Map<String, BigDecimal> getCategoryBreakdown(YearMonth month) {
        return expenseDetailRepository.findAll().stream()
                .filter(e -> e.getDate() != null && YearMonth.from(e.getDate()).equals(month))
                .filter(e -> e.getAmount().signum() > 0) // category chart is spend only, not income
                .collect(Collectors.groupingBy(
                        ExpenseDetail::getCategory,
                        Collectors.reducing(BigDecimal.ZERO, ExpenseDetail::getAmount, BigDecimal::add)
                ));
    }

    public java.util.List<ExpenseDetail> list(LocalDate from, LocalDate to, String category) {
        return expenseDetailRepository.findAll().stream()
                .filter(e -> from == null || (e.getDate() != null && !e.getDate().isBefore(from)))
                .filter(e -> to == null || (e.getDate() != null && !e.getDate().isAfter(to)))
                .filter(e -> category == null || category.equalsIgnoreCase(e.getCategory()))
                .sorted(Comparator.comparing(ExpenseDetail::getDate, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    private BigDecimal parseAmount(Object raw) {
        if (raw == null) return BigDecimal.ZERO;
        try {
            return new BigDecimal(raw.toString());
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }

    private String str(Map<String, Object> fields, String key, String fallback) {
        Object val = fields.get(key);
        return val != null ? val.toString() : fallback;
    }
}