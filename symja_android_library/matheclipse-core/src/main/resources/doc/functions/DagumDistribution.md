## DagumDistribution

```
DagumDistribution(p, a, b)
```

> returns the Dagum distribution with the shapes `p` and `a` and the scale `b`.

The distribution function is `(1+(x/b)^(-a))^(-p)` for `x > 0`. The mean exists for `a > 1`, the variance for `a > 2`. `RandomVariate` samples through the `InverseCDF`.

See
* [Wikipedia - Dagum distribution](https://en.wikipedia.org/wiki/Dagum_distribution)

### Examples

```
>> CDF(DagumDistribution(2, 3, 1), 1.0)
0.25

>> InverseCDF(DagumDistribution(2, 3, 1), 0.75)
1.86281

>> N(Mean(DagumDistribution(2, 3, 1)))
1.61227
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), `SinghMaddalaDistribution`, `LogLogisticDistribution`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of DagumDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L443)
