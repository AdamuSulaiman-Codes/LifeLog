package com.achlys20.LifeLog.dto;

import java.math.BigDecimal;

public record ExpenseStats(BigDecimal spend, BigDecimal income, BigDecimal net) {}