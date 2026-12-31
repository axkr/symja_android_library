## HotellingTSquareDistribution

```
HotellingTSquareDistribution(p, m)
```

> returns Hotelling's T-square distribution with the dimension `p` and `m` degrees of freedom.

It is the distribution of `p*m/(m-p+1)*F` for `F` with the distribution `FRatioDistribution(p, m-p+1)`.

See
* [Wikipedia - Hotelling's T-squared distribution](https://en.wikipedia.org/wiki/Hotelling%27s_T-squared_distribution)

### Examples

```
>> {Mean(HotellingTSquareDistribution(2, 9)), Variance(HotellingTSquareDistribution(2, 9))}
{3,18}

>> CDF(HotellingTSquareDistribution(2, 9), 3.0)
0.683594
```

### Related terms

[CDF](CDF.md), [InverseCDF](InverseCDF.md), [Mean](Mean.md), [PDF](PDF.md), [RandomVariate](RandomVariate.md), [Variance](Variance.md), `FRatioDistribution`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of HotellingTSquareDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClosedFormDistributions.java#L443)
