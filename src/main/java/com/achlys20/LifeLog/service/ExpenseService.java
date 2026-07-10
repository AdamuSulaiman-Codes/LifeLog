package com.achlys20.LifeLog.service;

import com.achlys20.LifeLog.entity.Entry;
import com.achlys20.LifeLog.entity.ExpenseDetail;
import com.achlys20.LifeLog.repository.ExpenseDetailRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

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

    // updates map uses String values since it's parsed from chat command text
    // (/edit ... :: amount=5000,category=Food) — different from the Object-typed
    // fields map used at classification time.
    public void updateFields(java.util.UUID entryId, Map<String, String> updates) {
        ExpenseDetail detail = expenseDetailRepository.findById(entryId)
                .orElseThrow(() -> new IllegalStateException("No ExpenseDetail for entry " + entryId));
        if (updates.containsKey("amount")) {
            try {
                detail.setAmount(new BigDecimal(updates.get("amount")));
            } catch (NumberFormatException ignored) { /* leave unchanged on bad input */ }
        }
        if (updates.containsKey("category")) detail.setCategory(updates.get("category"));
        if (updates.containsKey("merchant")) detail.setMerchant(updates.get("merchant"));
        expenseDetailRepository.save(detail);
    }

    public void deleteDetail(java.util.UUID entryId) {
        expenseDetailRepository.deleteById(entryId);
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