## GainPhaseMargins

```
GainPhaseMargins(sys)
```

> gives the list `{GainMargins(sys), PhaseMargins(sys)}`.

The model has one input and one output; it is a `TransferFunctionModel`, a `StateSpaceModel` or a rational expression in one variable. `FeedbackType->"Positive"` is for positive feedback, and `Method` is `"Solve"` or `"NSolve"`.

See
* [Wikipedia - Phase margin](https://en.wikipedia.org/wiki/Phase_margin)

### Examples

```
>> GainPhaseMargins(TransferFunctionModel(20.0/((s+1)*(s+2)*(s+4)),s))
{{{3.74166,4.5}},{{1.54858,1.11594}}}

>> GainPhaseMargins(TransferFunctionModel(2*E^(-s)/(s+1),s))
{{{2.02876,1.13091}},{{1.73205,0.362344}}}
```

### Related terms
[GainMargins](GainMargins.md), [PhaseMargins](PhaseMargins.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of GainPhaseMargins](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StabilityMargins.java#L45)
