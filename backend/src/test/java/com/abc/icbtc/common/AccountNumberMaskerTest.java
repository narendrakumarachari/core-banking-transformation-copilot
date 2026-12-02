package com.abc.icbtc.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** account numbers are masked to their last 4 characters. */
class AccountNumberMaskerTest {

    @Test
    void maskKeepsOnlyLastFourCharacters() {
        assertThat(AccountNumberMasker.mask("SAV-100001")).isEqualTo("***0001");
        assertThat(AccountNumberMasker.mask("CUR-100010")).isEqualTo("***0010");
        assertThat(AccountNumberMasker.mask("FD-100006")).isEqualTo("***0006");
    }

    @Test
    void maskHandlesNullAndShortValues() {
        assertThat(AccountNumberMasker.mask(null)).isNull();
        assertThat(AccountNumberMasker.mask("1234")).isEqualTo("****");
        assertThat(AccountNumberMasker.mask("")).isEqualTo("****");
    }

    @Test
    void maskInTextMasksAccountNumbersInsideFreeText() {
        String masked = AccountNumberMasker.maskInText(
                "Created account SAV-100001 for customer 3, related CUR-100002");

        assertThat(masked).isEqualTo("Created account ***0001 for customer 3, related ***0002");
        assertThat(masked).doesNotContain("SAV-100001", "CUR-100002");
    }

    @Test
    void maskInTextLeavesTextWithoutAccountNumbersUnchanged() {
        assertThat(AccountNumberMasker.maskInText("User logged in")).isEqualTo("User logged in");
        assertThat(AccountNumberMasker.maskInText(null)).isNull();
    }

    @Test
    void maskingIsIdempotent() {
        String once = AccountNumberMasker.maskInText("Account SAV-100001 is not active");
        String twice = AccountNumberMasker.maskInText(once);

        assertThat(once).isEqualTo("Account ***0001 is not active");
        assertThat(twice).isEqualTo(once);
    }
}
