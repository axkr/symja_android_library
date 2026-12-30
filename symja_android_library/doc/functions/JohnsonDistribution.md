## JohnsonDistribution

```
JohnsonDistribution(type, gamma, delta, mu, sigma)
```

> returns the Johnson distribution of the given `type`: `gamma + delta*g((x-mu)/sigma)` has the standard normal distribution.

`g(y)` is `y` for `"SN"` (a normal distribution), `Log(y)` for `"SL"` (log-normal), `ArcSinh(y)` for `"SU"` (unbounded) and `Log(y/(1-y))` for `"SB"` (bounded to `(mu, mu+sigma)`). `delta` and `sigma` are positive. The mean and the variance have closed forms for the types `"SN"`, `"SL"` and `"SU"`; for `"SB"` with inexact parameters they are computed with `NExpectation`. Another type is not a valid parameter.

See
* [Wikipedia - Johnson's SU-distribution](https://en.wikipedia.org/wiki/Johnson%27s_SU-distribution)

### Examples

```
>> {Mean(JohnsonDistribution("SN", 1, 2, 3, 4)), Variance(JohnsonDistribution("SN", 1, 2, 3, 4))}
{1,4}

>> N(Mean(JohnsonDistribution("SL", 1, 2, 3, 4)))
5.74916
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), [NormalDistribution](NormalDistribution.md), [LogNormalDistribution](LogNormalDistribution.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of JohnsonDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L443)
