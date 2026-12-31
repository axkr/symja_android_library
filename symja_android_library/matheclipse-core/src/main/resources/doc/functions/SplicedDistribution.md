## SplicedDistribution

```
SplicedDistribution({w1,w2,...,wn}, {c0,c1,...,cn}, {dist1,dist2,...,distn})
```

> represents the distribution which follows `dist_i` on the interval `c_(i-1) < x <= c_i` and has the probability `w_i/(w1+w2+...+wn)` there.

The thresholds must increase and the weights must not be negative. The first threshold can be `-Infinity` and the last one `Infinity`. The distributions are either all continuous or all discrete.

See
* [Wikipedia - Mixture distribution](https://en.wikipedia.org/wiki/Mixture_distribution)
* [Wikipedia - Truncated distribution](https://en.wikipedia.org/wiki/Truncated_distribution)

### Examples

A normal distribution on the left of `0` and an exponential distribution on the right, which has twice the weight:

```
>> PDF(SplicedDistribution({1,2}, {-Infinity,0,Infinity}, {NormalDistribution(0,1),ExponentialDistribution(1)}), x)
Piecewise({{Sqrt(2/Pi)/(3*E^(x^2/2)),x<=0},{2/(3*E^x),x>0}},0)
```

```
>> Mean(SplicedDistribution({1,1}, {0,1,3}, {UniformDistribution({0,1}),UniformDistribution({1,3})}))
5/4
```

```
>> InverseCDF(SplicedDistribution({1,1}, {0,1,3}, {UniformDistribution({0,1}),UniformDistribution({1,3})}), 3/4)
2
```

### Related terms
[CDF](CDF.md), [ExponentialDistribution](ExponentialDistribution.md), [Mean](Mean.md), [Median](Median.md), [NormalDistribution](NormalDistribution.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [UniformDistribution](UniformDistribution.md), [Variance](Variance.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SplicedDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StatisticsDerivedDistributions.java#L1950)
