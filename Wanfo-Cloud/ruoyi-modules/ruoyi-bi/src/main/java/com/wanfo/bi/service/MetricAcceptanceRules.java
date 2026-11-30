package com.wanfo.bi.service;

import java.math.BigDecimal;
import java.math.MathContext;

/** Exact decimal comparison against an independently supplied, scoped baseline. */
public final class MetricAcceptanceRules {
    private MetricAcceptanceRules() { }

    public record Difference(String status, String expected, String actual, String difference,
                             String relativeDifference, String permittedDifference) { }

    public static BigDecimal decimal(String value) {
        if (value == null || value.length() > 100 || !value.matches("-?[0-9]+(?:\\.[0-9]+)?")) {
            throw new IllegalArgumentException("请填写普通十进制数，不使用百分号或科学计数法");
        }
        BigDecimal number = new BigDecimal(value);
        if (number.precision() > 65 || number.scale() > 18) {
            throw new IllegalArgumentException("数值最多65位有效数字、18位小数");
        }
        return number;
    }

    public static Difference compare(String expected, String actual, String absoluteTolerance,
                                     String relativeTolerance) {
        BigDecimal baseline = decimal(expected);
        BigDecimal observed = decimal(actual);
        BigDecimal absolute = decimal(absoluteTolerance);
        BigDecimal relative = decimal(relativeTolerance);
        if (absolute.signum() < 0 || relative.signum() < 0 || relative.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("绝对容差不能为负，相对容差须在0～1之间");
        }
        BigDecimal difference = observed.subtract(baseline);
        BigDecimal permitted = absolute.max(baseline.abs().multiply(relative));
        String ratio = baseline.signum() == 0 ? null
                : difference.divide(baseline.abs(), MathContext.DECIMAL128).toPlainString();
        return new Difference(difference.abs().compareTo(permitted) <= 0 ? "PASSED" : "FAILED",
                baseline.toPlainString(), observed.toPlainString(), difference.toPlainString(),
                ratio, permitted.toPlainString());
    }
}
