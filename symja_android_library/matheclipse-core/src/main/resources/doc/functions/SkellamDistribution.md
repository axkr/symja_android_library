## SkellamDistribution

```
SkellamDistribution(mu1, mu2)
```

> returns the Skellam distribution of the difference `X1 - X2` of two independent Poisson variables with the means `mu1 > 0` and `mu2 > 0`. Its values are all the integers.

The probability of `k` is `E^(-mu1-mu2)*(mu1/mu2)^(k/2)*BesselI(k, 2*Sqrt(mu1*mu2))`. The `CDF` is `1 - MarcumQ(-Floor(x), Sqrt(2*mu1), Sqrt(2*mu2))`. `InverseCDF` searches the integers around the mean, and its values at `0` and `1` are `-Infinity` and `Infinity`; the `Median` of numeric parameters is `InverseCDF(dist, 1/2)`.

See
* [Wikipedia - Skellam distribution](https://en.wikipedia.org/wiki/Skellam_distribution)

### Examples

```
>> PDF(SkellamDistribution(3, 2), x)
((3/2)^(x/2)*BesselI(x,2*Sqrt(6)))/E^5

>> CDF(SkellamDistribution(3, 2), x)
1-MarcumQ(-Floor(x),Sqrt(6),2)

>> N(CDF(SkellamDistribution(3, 2), {-1, 0, 2}))
{0.246989,0.414711,0.757805}

>> {Mean(SkellamDistribution(a, b)), Variance(SkellamDistribution(a, b)), Kurtosis(SkellamDistribution(a, b))}
{a-b,a+b,3+1/(a+b)}

>> InverseCDF(SkellamDistribution(3, 2), {0.1, 0.9})
{-2,4}

>> Median(SkellamDistribution(3, 2))
1

>> CharacteristicFunction(SkellamDistribution(a, b), t)
E^(b*(-1+E^(-I*t))+a*(-1+E^(I*t)))
```

### Related terms
[CDF](CDF.md), [InverseCDF](InverseCDF.md), [MarcumQ](MarcumQ.md), [Mean](Mean.md), [PDF](PDF.md), [PoissonDistribution](PoissonDistribution.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SkellamDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L1302)
