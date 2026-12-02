package com.abc.icbtc.web.dto;

/** One executed test case inside a validation run. */
public record ValidationResultDto(
        Long testCaseId,
        String name,
        String category,
        boolean passed,
        String expectedResult,
        String actualResult,
        String detail) {
}
