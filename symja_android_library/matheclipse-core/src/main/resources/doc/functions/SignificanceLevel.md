## SignificanceLevel

```
SignificanceLevel -> a
```

> is an option of hypothesis tests: the hypothesis is rejected if the p-value is below `a`. The default is `1/20`.

`SignificanceLevel` has no evaluation of its own. It decides the properties `"TestConclusion"` and `"ShortTestConclusion"`.

See
* [Wikipedia - Statistical significance](https://en.wikipedia.org/wiki/Statistical_significance)

### Examples

```
>> ZTest({1.2, 0.8, 1.5, 0.9}, 1, 0, "ShortTestConclusion")
Reject

>> ZTest({1.2, 0.8, 1.5, 0.9}, 1, 0, "ShortTestConclusion", SignificanceLevel -> 0.01)
Do not reject
```

### Related terms
[AlternativeHypothesis](AlternativeHypothesis.md), [ZTest](ZTest.md), [TTest](TTest.md), [MannWhitneyTest](MannWhitneyTest.md)
