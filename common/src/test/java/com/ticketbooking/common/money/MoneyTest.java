package com.ticketbooking.common.money;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MoneyTest {

    @Test
    void amountIsScaledToCurrencyMinorUnits() {
        assertThat(Money.of("25", "AZN").amount()).isEqualByComparingTo("25.00");
        assertThat(Money.of("25", "AZN").amount().scale()).isEqualTo(2);
    }

    @Test
    void usesBankersRounding() {
        assertThat(Money.of("10.125", "AZN").amount()).isEqualTo(new BigDecimal("10.12"));
        assertThat(Money.of("10.135", "AZN").amount()).isEqualTo(new BigDecimal("10.14"));
    }

    @Test
    void addsAndMultipliesForOrderTotals() {
        Money vip = Money.of("120.00", "AZN");
        Money standard = Money.of("35.50", "AZN");

        Money total = vip.times(2).add(standard.times(3));

        assertThat(total).isEqualTo(Money.of("346.50", "AZN"));
    }

    @Test
    void refusesToMixCurrencies() {
        assertThatThrownBy(() -> Money.of("1", "AZN").add(Money.of("1", "USD")))
                .isInstanceOf(CurrencyMismatchException.class)
                .hasMessageContaining("AZN")
                .hasMessageContaining("USD");
    }

    @Test
    void negativeQuantityIsRejected() {
        assertThatThrownBy(() -> Money.of("10", "AZN").times(-1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void comparesAmounts() {
        assertThat(Money.of("10", "AZN").isGreaterThan(Money.of("9.99", "AZN"))).isTrue();
        assertThat(Money.zero(java.util.Currency.getInstance("AZN")).isPositive()).isFalse();
        assertThat(Money.of("-1", "AZN").isNegative()).isTrue();
    }
}
