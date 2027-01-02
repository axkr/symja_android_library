## LQOutputRegulatorGains

```
LQOutputRegulatorGains(sys, {q, r})
```

> gives the gains `k` for which the feedback `u = -k.x` makes the integral of `y.q.y + u.r.u` with the outputs `y` of the state-space model as small as possible. For a discrete-time model it is the sum of these terms.

```
LQOutputRegulatorGains(sys, {q, r, p})
```

> adds the term `2*y.p.u`.

```
LQOutputRegulatorGains(sys, weights, property)
```

> gives a property or a list of properties, such as `"ClosedLoopSystem"` or `"ClosedLoopPoles"`.

Instead of a model an association can be given, with the keys `"InputModel"`, `"FeedbackInputs"` for the numbers of the inputs which are used, and `"RegulatedOutputs"` for the numbers of the outputs in the integral.

See
* [Wikipedia - Linear–quadratic regulator](https://en.wikipedia.org/wiki/Linear%E2%80%93quadratic_regulator)

### Examples

```
>> LQOutputRegulatorGains(StateSpaceModel({{{0,1},{0,0}},{{0},{1}},{{1,0}}}),{{{1}},{{1}}})
{{1,Sqrt(2)}}
```

### Related terms
[LQRegulatorGains](LQRegulatorGains.md), [DiscreteLQRegulatorGains](DiscreteLQRegulatorGains.md), [StateFeedbackGains](StateFeedbackGains.md), [RiccatiSolve](RiccatiSolve.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of LQOutputRegulatorGains](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/LQDesign.java#L190)
