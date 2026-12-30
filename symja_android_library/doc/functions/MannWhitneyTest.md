## MannWhitneyTest

```
MannWhitneyTest({x, y})
```

> gives the p-value of the Mann-Whitney test that the medians of the samples `x` and `y` are equal.

```
MannWhitneyTest({x, y}, d)
```

> tests whether the difference of the medians is `d`.

```
MannWhitneyTest({x, y}, d, property)
```

> gives a property such as `"TestStatistic"` or `"ShortTestConclusion"`.

Only values of the test statistic strictly beyond the observed one count for the p-value, so it can be `0`. The options are `AlternativeHypothesis` and `SignificanceLevel`.

See
* [Wikipedia - Mann–Whitney U test](https://en.wikipedia.org/wiki/Mann–Whitney_U_test)

### Examples

```
>> MannWhitneyTest({{3, 5, 8, 9}, {1, 2, 4, 6}})
0.114286

>> MannWhitneyTest({{3, 5, 8, 9}, {1, 2, 4, 6}}, 0, "TestStatistic")
3.0

>> MannWhitneyTest({{3, 5, 8, 9}, {1, 2, 4, 6}}, 0, AlternativeHypothesis -> "Greater")
0.0571429

>> MannWhitneyTest({{3, 5, 8, 9}, {1, 2, 4, 6}}, 0, "ShortTestConclusion")
Do not reject
```

### Related terms
[ZTest](ZTest.md), [TTest](TTest.md), [AlternativeHypothesis](AlternativeHypothesis.md), [SignificanceLevel](SignificanceLevel.md)

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of MannWhitneyTest](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/MannWhitneyTest.java#L34)
