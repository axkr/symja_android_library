## DiscreteLQRegulatorGains

```
DiscreteLQRegulatorGains(sys, {q, r}, period)
```

> gives the gains `k` of the feedback `u = -k.x` for a continuous-time state-space model with a sampled controller, which makes the integral of `x.q.x + u.r.u` as small as possible. The input is constant during each sampling period.

```
DiscreteLQRegulatorGains(sys, {q, r, p}, period)
```

> adds the term `2*x.p.u`.

```
DiscreteLQRegulatorGains(sys, weights, period, property)
```

> gives a property such as `"ClosedLoopSystem"`, `"DiscreteTimeWeights"`, `"DiscreteTimeDesignModel"` or `"DiscreteTimeClosedLoopPoles"`, or a list of properties.

`"DiscreteTimeWeights"` are the weights of the states and the inputs at the samples, whose sum is the integral.

See
* [Wikipedia - Linear–quadratic regulator](https://en.wikipedia.org/wiki/Linear%E2%80%93quadratic_regulator)

### Examples

```
>> DiscreteLQRegulatorGains(StateSpaceModel({{{-1.0}},{{1}}}),{{{1}},{{1}}},0.5)
{{0.297905}}

>> DiscreteLQRegulatorGains(StateSpaceModel({{{0}},{{1}}}),{{{1}},{{1}}},h,"DiscreteTimeWeights")
{{{h}},{{1/3*(3*h+h^3)}},{{h^2/2}}}
```

### Related terms
[LQRegulatorGains](LQRegulatorGains.md), [LQOutputRegulatorGains](LQOutputRegulatorGains.md), [DiscreteLQEstimatorGains](DiscreteLQEstimatorGains.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of DiscreteLQRegulatorGains](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/LQDesign.java#L113)
