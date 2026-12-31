## PhaseMargins

```
PhaseMargins(sys)
```

> gives the list of `{w, p}` with the frequencies `w` at which the absolute value of the transfer function of `sys` is `1` and the angles `p` between its value and `-1` in radians, with `-Pi < p <= Pi`.

The model has one input and one output; it is a `TransferFunctionModel`, a `StateSpaceModel` or a rational expression in one variable. `FeedbackType->"Positive"` is for positive feedback, and `Method` is `"Solve"` or `"NSolve"`.

See
* [Wikipedia - Phase margin](https://en.wikipedia.org/wiki/Phase_margin)

### Examples

```
>> PhaseMargins(TransferFunctionModel(3/(s*(s+1)),s))
{{Sqrt(1/2*(-1+Sqrt(37))),ArcTan(Sqrt(2/(-1+Sqrt(37))))}}

>> PhaseMargins(TransferFunctionModel(3/(s*(s+1)),s))//N
{{1.59417,0.560241}}
```

### Related terms
[GainMargins](GainMargins.md), [GainPhaseMargins](GainPhaseMargins.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of PhaseMargins](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StabilityMargins.java#L45)
