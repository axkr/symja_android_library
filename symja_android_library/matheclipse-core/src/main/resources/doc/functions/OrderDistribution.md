## OrderDistribution

```
OrderDistribution({dist, n}, k)
```

> returns the distribution of the `k`-th smallest of `n` independent values with the distribution `dist`.

Its distribution function is `BetaRegularized(CDF(dist, x), k, n-k+1)` and its `InverseCDF` is that of `dist` at `InverseBetaRegularized(q, k, n-k+1)`, which is written out for `k == 1` and `k == n`. It is continuous or discrete as `dist` is. For a continuous `dist` the pieces of `PDF` and `CDF` are combined with `PiecewiseExpand`, and the mean and the variance are integrals of the density.

See
* [Wikipedia - Order statistic](https://en.wikipedia.org/wiki/Order_statistic)

### Examples

```
>> Simplify(CDF(OrderDistribution({UniformDistribution({0, 1}), 3}, 2), 1/3))
7/27

>> NExpectation(x, x \[Distributed] OrderDistribution({UniformDistribution({0, 1}), 3}, 2))
0.5
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), `BetaDistribution`, [UniformDistribution](UniformDistribution.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of OrderDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L1585)
