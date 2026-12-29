package com.stagepost.team;

import java.math.BigDecimal;

/**
 * A loan as the team knows it. {@code riskScore} is filled in during the workflow.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public record Loan(BigDecimal amount, String country, String product, Integer riskScore) {
}
