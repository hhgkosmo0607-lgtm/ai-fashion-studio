package com.aifashion.platform.money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * USD amount with the ledger's precision (NUMERIC(12,6)).
 */
public record Money(BigDecimal amount) implements Comparable<Money> {

	public static final int SCALE = 6;

	public static final Money ZERO = new Money(BigDecimal.ZERO);

	public Money {
		Objects.requireNonNull(amount, "amount");
		if (amount.signum() < 0) {
			throw new IllegalArgumentException("money cannot be negative: " + amount);
		}
		amount = amount.setScale(SCALE, RoundingMode.HALF_UP);
	}

	public static Money usd(String amount) {
		return new Money(new BigDecimal(amount));
	}

	public static Money usd(BigDecimal amount) {
		return new Money(amount);
	}

	public Money plus(Money other) {
		return new Money(amount.add(other.amount));
	}

	public boolean isGreaterThan(Money other) {
		return compareTo(other) > 0;
	}

	public boolean isZero() {
		return amount.signum() == 0;
	}

	@Override
	public int compareTo(Money other) {
		return amount.compareTo(other.amount);
	}

	@Override
	public String toString() {
		return "$" + amount.toPlainString();
	}

}
