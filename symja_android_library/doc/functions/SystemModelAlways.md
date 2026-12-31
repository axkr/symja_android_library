## SystemModelAlways

```
SystemModelAlways(t, statement)
```

> is the requirement that the `statement` is true at every time `t` of a simulation.

```
SystemModelAlways(t, condition, statement)
```

> requires it at the times at which the `condition` is true.

A single time at which the statement is false is a failure: `"x"[t] > 0` fails for a variable which starts at `0`, and `"x"[t] >= 0` doesn't.

The expression has a meaning only in [SystemModelValidate](SystemModelValidate.md); by itself it stays unevaluated.

The function is part of the `matheclipse-model` module.

### Examples

```
>> CreateSystemModel("Swing", {x''(t) == -x(t), x(0) == 0, x'(0) == 1}, t);

>> SystemModelValidate("Swing", SystemModelAlways(t, "x"[t] < 1/2), <|"SimulationInterval" -> 4|>, "FailureIntervals")
{{{0.523599,2.61799}}}

>> SystemModelValidate("Swing", SystemModelAlways(t, t > 3, "x"[t] < 1/2), <|"SimulationInterval" -> 4|>, "FailureIntervals")
{}
```

### Related terms 
[SystemModelValidate](SystemModelValidate.md), [SystemModelEventually](SystemModelEventually.md), [SystemModelSustain](SystemModelSustain.md)

### Github

* [Implementation of SystemModelAlways](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/Validation.java)
