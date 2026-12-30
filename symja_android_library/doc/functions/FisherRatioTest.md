## FisherRatioTest

```
FisherRatioTest(data, var0)
```

> tests whether the variance of `data` is `var0` (`1` by default) through `(n-1)*s^2/var0` with a chi-square distribution; the result is the p-value.

`FisherRatioTest({data1, data2}, ratio)` tests the ratio of the variances of two samples with an F distribution. The properties and options are those of `ZTest`.

See
* [Wikipedia - F-test of equality of variances](https://en.wikipedia.org/wiki/F-test_of_equality_of_variances)

### Examples

```
>> FisherRatioTest({2.0, 4.0, 6.0, 8.0}, 5, "TestStatistic")
4.0

>> FisherRatioTest({{2.0, 4.0, 6.0, 8.0}, {1.0, 2.0, 3.0, 4.0}}, 1, "TestData")
{4.0,0.284757}
```

### Related terms

[VarianceEquivalenceTest](VarianceEquivalenceTest.md), [ZTest](ZTest.md), [Variance](Variance.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of FisherRatioTest](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/HypothesisTestFunctions.java#L224)
