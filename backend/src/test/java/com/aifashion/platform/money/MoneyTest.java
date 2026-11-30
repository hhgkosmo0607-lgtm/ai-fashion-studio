package com.aifashion.platform.money;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class MoneyTest {

	@Test
	void keepsLedgerPrecision() {
		assertThat(Money.usd("0.0000004").amount().toPlainString()).isEqualTo("0.000000");
		assertThat(Money.usd("0.0000005").amount().toPlainString()).isEqualTo("0.000001");
	}

	@Test
	void addsAndCompares() {
		Money total = Money.usd("0.25").plus(Money.usd("0.75"));
		assertThat(total).isEqualTo(Money.usd("1"));
		assertThat(total.isGreaterThan(Money.usd("0.999999"))).isTrue();
	}

	@Test
	void rejectsNegative() {
		assertThatIllegalArgumentException().isThrownBy(() -> Money.usd("-0.01"));
	}

}
