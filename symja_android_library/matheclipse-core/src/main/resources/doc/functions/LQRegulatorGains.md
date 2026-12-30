## LQRegulatorGains

```
LQRegulatorGains(sys, {q, r})
```

> gives the gains `k` for which the feedback `u = -k.x` makes the integral of `x.q.x + u.r.u` as small as possible. For a discrete-time model it is the sum of these terms.

```
LQRegulatorGains(sys, {q, r, p})
```

> adds the term `2*x.p.u`.

The third argument is a property or a list of properties, such as `"ClosedLoopSystem"`, `"ClosedLoopPoles"`, `"ControllerModel"` or `"FeedbackGains"`; `"Data"` gives an object with all of them.

Instead of a model an association can be given, with the keys `"InputModel"`, `"FeedbackInputs"` for the numbers of the inputs which are used, and `"TrackedOutputs"` for the numbers of the outputs which follow reference signals. The gains then have additional columns for the integrals of the tracking errors.

See
* [Wikipedia - Linear–quadratic regulator](https://en.wikipedia.org/wiki/Linear%E2%80%93quadratic_regulator)

### Examples

```
>> LQRegulatorGains(StateSpaceModel({{{-3}},{{1}}}),{{{7}},{{1}}})
{{1}}

>> LQRegulatorGains(StateSpaceModel({{{0,1},{0,0}},{{0},{1}}}),{{{1,0},{0,1}},{{1}}})
{{1,Sqrt(3)}}

>> LQRegulatorGains(StateSpaceModel({{{a}},{{b}}}),{{{q}},{{r}}})
{{(a+Sqrt(a^2+(b^2*q)/r))/b}}
```

### Related terms
[LQGRegulator](LQGRegulator.md), [StateFeedbackGains](StateFeedbackGains.md), [RiccatiSolve](RiccatiSolve.md), [DiscreteRiccatiSolve](DiscreteRiccatiSolve.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of LQRegulatorGains](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ControlDesign.java#L1392)
