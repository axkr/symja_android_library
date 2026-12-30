## SystemModelEventually

```
SystemModelEventually(t, statement)
```

> is the requirement that the `statement` is true at some time `t` of a simulation.

```
SystemModelEventually(t, condition, statement)
```

> requires that it is true at a time at which the `condition` is true, too.

A single time is enough, so `"x"[t] == 1/2` asks whether the variable passes the value `1/2`.

The expression has a meaning only in [SystemModelValidate](SystemModelValidate.md); by itself it stays unevaluated.

The function is part of the `matheclipse-model` module.

### Examples

```
>> CreateSystemModel("Swing", {x''(t) == -x(t), x(0) == 0, x'(0) == 1}, t);

>> SystemModelValidate("Swing", SystemModelEventually(t, "x"[t] > 0.9), <|"SimulationInterval" -> 4|>, "FailureIntervals")
{}

>> SystemModelValidate("Swing", SystemModelEventually(t, "x"[t] > 2), <|"SimulationInterval" -> 4|>, "FailureIntervals")
{{{0.0,4.0}}}
```

### Related terms 
[SystemModelValidate](SystemModelValidate.md), [SystemModelAlways](SystemModelAlways.md), [SystemModelUntil](SystemModelUntil.md)

### Github

* [Implementation of SystemModelEventually](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/Validation.java)
