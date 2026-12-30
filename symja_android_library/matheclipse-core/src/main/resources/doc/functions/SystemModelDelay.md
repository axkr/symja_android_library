## SystemModelDelay

```
SystemModelDelay(statement, d)
```

> is true at a time `t` if the `statement` was true at the time `t-d`.

```
SystemModelDelay(statement, {min, max})
```

> is true if the statement was true at some time from `t-max` to `t-min`. Before the start of the simulation a statement isn't true.

The expression has a meaning only in [SystemModelValidate](SystemModelValidate.md); by itself it stays unevaluated.

The function is part of the `matheclipse-model` module.

### Examples

```
>> CreateSystemModel("Swing", {x''(t) == -x(t), x(0) == 0, x'(0) == 1}, t);

>> SystemModelValidate("Swing", SystemModelAlways(t, !SystemModelDelay("x"[t] > 1/2, 1)), <|"SimulationInterval" -> 4|>, "FailureIntervals")
{{{1.5236,3.61799}}}
```

### Related terms 
[SystemModelValidate](SystemModelValidate.md), [SystemModelSustain](SystemModelSustain.md), [SystemModelUntil](SystemModelUntil.md)

### Github

* [Implementation of SystemModelDelay](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/TruthSignal.java)
