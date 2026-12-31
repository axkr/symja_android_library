## SystemModelSustain

```
SystemModelSustain(statement, {min, max})
```

> is true during the intervals in which the `statement` is true and whose length is between `min` and `max`. `max` can be `Infinity`.

The expression has a meaning only in [SystemModelValidate](SystemModelValidate.md); by itself it stays unevaluated.

The function is part of the `matheclipse-model` module.

### Examples

```
>> CreateSystemModel("Swing", {x''(t) == -x(t), x(0) == 0, x'(0) == 1}, t);

>> SystemModelValidate("Swing", SystemModelAlways(t, !SystemModelSustain("x"[t] > 1/2, {2, Infinity})), <|"SimulationInterval" -> 4|>, "FailureIntervals")
{{{0.523599,2.61799}}}
```

### Related terms 
[SystemModelValidate](SystemModelValidate.md), [SystemModelDelay](SystemModelDelay.md), [SystemModelUntil](SystemModelUntil.md)

### Github

* [Implementation of SystemModelSustain](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/TruthSignal.java)
