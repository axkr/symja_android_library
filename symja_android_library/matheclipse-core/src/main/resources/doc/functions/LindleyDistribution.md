## LindleyDistribution

```
LindleyDistribution(delta)
```

> returns the Lindley distribution with the parameter `delta`.

`delta` is positive. It mixes `ExponentialDistribution(delta)` and `GammaDistribution(2, 1/delta)`; `InverseCDF` goes through `ProductLog`. `RandomVariate` samples through the `InverseCDF`.

See
* [Wikipedia - Lindley distribution](https://en.wikipedia.org/wiki/Lindley_distribution)

### Examples

```
>> {Mean(LindleyDistribution(2)), Variance(LindleyDistribution(2))}
{2/3,7/18}

>> InverseCDF(LindleyDistribution(2), 0.5)
0.487206
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), [ExponentialDistribution](ExponentialDistribution.md), [GammaDistribution](GammaDistribution.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of LindleyDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L443)
