## GainMargins

```
GainMargins(sys)
```

> gives the list of `{w, g}` with the frequencies `w` at which the transfer function of `sys` is negative and the factors `g` which make it `-1` there. With such a factor the loop with negative feedback is at the edge of its stability.

The model has one input and one output; it is a `TransferFunctionModel`, a `StateSpaceModel` or a rational expression in one variable. `FeedbackType->"Positive"` is for positive feedback, and `Method` is `"Solve"` or `"NSolve"`.

A model with a delay has infinitely many such frequencies; those up to the smallest margin after the last frequency of the phase margins are given. If the magnitude rises without an end, the list ends at the first margin of this rise.

See
* [Wikipedia - Phase margin](https://en.wikipedia.org/wiki/Phase_margin)

### Examples

```
>> GainMargins(TransferFunctionModel(20/((s+1)*(s+2)*(s+4)),s))
{{Sqrt(14),9/2}}
```

### Related terms
[PhaseMargins](PhaseMargins.md), [GainPhaseMargins](GainPhaseMargins.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of GainMargins](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StabilityMargins.java#L45)
