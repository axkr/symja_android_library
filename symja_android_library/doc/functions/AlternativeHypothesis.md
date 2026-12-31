## AlternativeHypothesis

```
AlternativeHypothesis -> alt
```

> is an option of hypothesis tests, which names the alternative the hypothesis is tested against: `"Unequal"` (the default), `"Less"` or `"Greater"`.

`AlternativeHypothesis` has no evaluation of its own.

See
* [Wikipedia - Alternative hypothesis](https://en.wikipedia.org/wiki/Alternative_hypothesis)

### Examples

```
>> ZTest({1.2, 0.8, 1.5, 0.9}, 1, 0)
0.0278069

>> ZTest({1.2, 0.8, 1.5, 0.9}, 1, 0, AlternativeHypothesis -> "Greater")
0.0139034
```

### Related terms
[SignificanceLevel](SignificanceLevel.md), [ZTest](ZTest.md), [TTest](TTest.md), [MannWhitneyTest](MannWhitneyTest.md)
