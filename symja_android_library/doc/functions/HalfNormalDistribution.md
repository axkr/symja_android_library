## HalfNormalDistribution

```
HalfNormalDistribution(theta)
```

> returns a half-normal distribution with the scale inversely proportional to `theta`: the distribution of the absolute value of a normal variate with mean `0` and standard deviation `Sqrt(Pi/2)/theta`.
    
See 
* [Wikipedia - Half-normal distribution](https://en.wikipedia.org/wiki/Half-normal_distribution)
 
### Examples

```
>> PDF(HalfNormalDistribution(t), x)
Piecewise({{(2*t)/(E^((t^2*x^2)/Pi)*Pi),x>0}},0)

>> CDF(HalfNormalDistribution(t), x)
Piecewise({{Erf((t*x)/Sqrt(Pi)),x>0}},0)

>> {Mean(HalfNormalDistribution(t)), Variance(HalfNormalDistribution(t))}
{1/t,(-2+Pi)/(2*t^2)}
```

### Related terms 
[CDF](CDF.md), [Kurtosis](Kurtosis.md), [Mean](Mean.md), [Median](Median.md), [NormalDistribution](NormalDistribution.md), [PDF](PDF.md), [Quantile](Quantile.md), [RandomVariate](RandomVariate.md), [Skewness](Skewness.md), [StandardDeviation](StandardDeviation.md), [Variance](Variance.md) 

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of HalfNormalDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StatisticsContinousDistribution.java#L8027)
