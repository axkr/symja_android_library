## ZTest

```
ZTest(data, var, mu0)
```

> tests whether the mean of `data` is `mu0` (`0` by default) for a known variance `var`; the result is the p-value.

`var` is the sample variance for `Automatic`. `ZTest({data1, data2}, var, mu0)` tests the difference of two means. A fourth argument names a property: `"PValue"`, `"TestStatistic"`, `"TestData"`, `"TestDataTable"`, `"ShortTestConclusion"` or a list of them. Options are `AlternativeHypothesis -> "Unequal" | "Less" | "Greater"` and `SignificanceLevel`.

See
* [Wikipedia - Z-test](https://en.wikipedia.org/wiki/Z-test)

### Examples

```
>> ZTest({2.0, 4.0, 6.0, 8.0}, 4, 3)
0.0455003

>> ZTest({2.0, 4.0, 6.0, 8.0}, 4, 3, "TestData")
{2.0,0.0455003}
```

### Related terms

[TTest](TTest.md), `LocationTest`, [FisherRatioTest](FisherRatioTest.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ZTest](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/HypothesisTestFunctions.java#L193)
