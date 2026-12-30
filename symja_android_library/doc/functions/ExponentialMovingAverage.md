## ExponentialMovingAverage

```
ExponentialMovingAverage(list, a)
```

> gives the averages `y1 = x1`, `yk = (1-a)*y(k-1) + a*xk` of the elements of a list or of the values of a series.

See:
* [Wikipedia - Exponential smoothing](https://en.wikipedia.org/wiki/Exponential_smoothing)

### Examples

```
>> ExponentialMovingAverage({8,2,6,6},1/4)
{8,13/2,51/8,201/32}

>> ExponentialMovingAverage({u,v},w)
{u,u*(1-w)+v*w}
```

### Related terms
[TimeSeries](TimeSeries.md)

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of ExponentialMovingAverage](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/TemporalOperations.java#L707)
