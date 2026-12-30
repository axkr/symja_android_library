## SliceDistribution

```
SliceDistribution(proc, t)
```

> returns the distribution of the random process `proc` at the time `t`.

```
SliceDistribution(proc, {t1, t2, ...})
```

> returns the joint distribution at the times `t1, t2, ...`.

The slice at a time is `proc[t]`, such as a `NormalDistribution` of a `WienerProcess`. The joint distribution of a `WienerProcess` is a `BinormalDistribution` for two times and a `MultinormalDistribution` with the covariances `sigma^2*Min(ti, tj)` for more. The slice of a `DiscreteMarkovProcess(alpha, m)` at an integer time `t`, also written `DiscreteMarkovProcess(alpha, m)[t]`, stays unevaluated: it is the distribution `alpha.m^t` of the states `1, 2, ..., n`.

See
* [Wikipedia - Stochastic process](https://en.wikipedia.org/wiki/Stochastic_process)

### Examples

```
>> SliceDistribution(WienerProcess(1, 2), {1, 2})
BinormalDistribution({1,2},{2,2*Sqrt(2)},1/Sqrt(2))

>> PDF(SliceDistribution(DiscreteMarkovProcess(1, {{1/2, 1/2}, {1/4, 3/4}}), 2), k)
3/8*Boole(k==1)+5/8*Boole(k==2)
```

### Related terms

[StationaryDistribution](StationaryDistribution.md), `DiscreteMarkovProcess`, `WienerProcess`, `PoissonProcess`, [GeometricBrownianMotionProcess](GeometricBrownianMotionProcess.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SliceDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ProcessDistributions.java#L435)
