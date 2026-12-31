## SystemModelUntil

```
SystemModelUntil(statement1, statement2)
```

> is true from the start of an interval in which `statement1` is true until `statement2` becomes true in this interval. If `statement2` doesn't become true there, it isn't true in the interval.

The expression has a meaning only in [SystemModelValidate](SystemModelValidate.md); by itself it stays unevaluated.

The function is part of the `matheclipse-model` module.

### Examples

```
>> CreateSystemModel("Swing", {x''(t) == -x(t), x(0) == 0, x'(0) == 1}, t);

>> SystemModelValidate("Swing", SystemModelAlways(t, !SystemModelUntil("x"[t] > 0, "x"[t] > 1/2)), <|"SimulationInterval" -> 4|>, "FailureIntervals")
{{{0.0,0.523599}}}
```

### Related terms 
[SystemModelValidate](SystemModelValidate.md), [SystemModelSustain](SystemModelSustain.md), [SystemModelDelay](SystemModelDelay.md)

### Github

* [Implementation of SystemModelUntil](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/TruthSignal.java)
