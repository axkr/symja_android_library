## GeometricBrownianMotionProcess

```
GeometricBrownianMotionProcess(mu, sigma, x0)
```

> represents the geometric Brownian motion `x0*E^((mu-sigma^2/2)*t + sigma*W(t))` with the drift `mu`, the volatility `sigma` and the start value `x0`.

`GeometricBrownianMotionProcess(mu, sigma, x0)[t]` is the `LogNormalDistribution` of the process at the time `t`. `RandomFunction` simulates its paths.

See
* [Wikipedia - Geometric Brownian motion](https://en.wikipedia.org/wiki/Geometric_Brownian_motion)

### Examples

```
>> GeometricBrownianMotionProcess(1/10, 1/5, 3)[t]
LogNormalDistribution(2/25*t+Log(3),Sqrt(t)/5)

>> Variance(GeometricBrownianMotionProcess(m, s, x0)[t])
E^(2*m*t)*(-1+E^(s^2*t))*x0^2
```

### Related terms

`WienerProcess`, [SliceDistribution](SliceDistribution.md), `RandomFunction`, [LogNormalDistribution](LogNormalDistribution.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of GeometricBrownianMotionProcess](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ProcessDistributions.java#L861)
