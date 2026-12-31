## VarianceEquivalenceTest

```
VarianceEquivalenceTest({data1, data2, ...})
```

> tests whether the samples have the same variance; the result is the p-value of the automatic test.

The tests are `"Bartlett"`, `"BrownForsythe"`, `"Conover"`, `"Levene"` and, for two samples, `"FisherRatio"`. The automatic test is `"FisherRatio"` for two samples and `"Levene"` for more if the residuals look normal, and `"Conover"` otherwise, also if a sample is constant. Tests without a value for the samples are left out. A second argument is a test, `All`, `"HypothesisTestData"` or a property of that object.

See
* [Wikipedia - Levene test](https://en.wikipedia.org/wiki/Levene%27s_test)

### Examples

```
>> VarianceEquivalenceTest({{1., 2., 3., 4., 5.}, {2., 4., 6., 8., 10.}}, All)
{0.207784,0.189404,0.127189,0.208,0.189404}

>> VarianceEquivalenceTest({{1., 2., 3., 4., 5.}, {2., 4., 6., 8., 10.}}, "AutomaticTest")
FisherRatio
```

### Related terms

[FisherRatioTest](FisherRatioTest.md), `LocationTest`, `HypothesisTestData`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of VarianceEquivalenceTest](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/HypothesisTestFunctions.java#L421)
