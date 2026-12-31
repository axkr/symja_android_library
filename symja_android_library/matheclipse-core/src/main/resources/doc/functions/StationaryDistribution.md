## StationaryDistribution

```
StationaryDistribution(proc)
```

> returns the stationary distribution of the random process `proc`.

The stationary distribution of a `DiscreteMarkovProcess(alpha, m)` is the limit of the averages of the state distributions `alpha.m^t`. Each closed class of states has a unique distribution `pi` with `pi.m == pi`; it is weighted with the probability to enter the class from the start distribution, so a chain with more than one closed class depends on its start. The `CDF` of a symbol is a step function. For a weakly stationary `ARProcess`, `MAProcess` or `ARMAProcess` without a constant it is the normal distribution with the autocovariance at the lag 0. For an `OrnsteinUhlenbeckProcess` it is the normal distribution with the long term mean and the variance `sigma^2/(2*theta)`.

See
* [Wikipedia - Stationary distribution](https://en.wikipedia.org/wiki/Stationary_distribution)

### Examples

```
>> PDF(StationaryDistribution(DiscreteMarkovProcess(1, {{1/2, 1/2}, {1/4, 3/4}})), k)
Piecewise({{Boole(k==1)/3+2/3*Boole(k==2),1<=k<=2}},0)

>> StationaryDistribution(OrnsteinUhlenbeckProcess(0, 1, 2))
NormalDistribution(0,1/2)
```

### Related terms

[SliceDistribution](SliceDistribution.md), [FirstPassageTimeDistribution](FirstPassageTimeDistribution.md), `DiscreteMarkovProcess`, `OrnsteinUhlenbeckProcess`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of StationaryDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ProcessDistributions.java#L500)
