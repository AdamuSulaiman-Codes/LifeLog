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

    // Adjust field/getter names here if your ExpenseDetail entity differs slightly
    // from the guide's sketch (amount, category, merchant, date).
    public void createDetail(Entry entry, Map<String, Object> fields) {
        ExpenseDetail detail = new ExpenseDetail();
        detail.setEntry(entry);
        detail.setAmount(parseAmount(fields.get("amount")));
        detail.setCategory(str(fields, "category", "Misc"));
        detail.setMerchant(str(fields, "merchant", null));
        detail.setDate(LocalDate.now());
        expenseDetailRepository.save(detail);
    }

    // JSON numbers come back from Jackson as Integer/Double/Long depending on the
    // value — this converts whatever we got into a BigDecimal safely rather than
    // assuming one specific type and risking a ClassCastException.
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