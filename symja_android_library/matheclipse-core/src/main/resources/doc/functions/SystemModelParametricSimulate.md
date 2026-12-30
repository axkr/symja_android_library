## SystemModelParametricSimulate

```
SystemModelParametricSimulate(model, v, {p1, p2, ...})
```

> gives a `ParametricFunction` of the parameters `p1, p2, ...`, whose value is the function of the time for the variable `v`.

```
SystemModelParametricSimulate(model, {v1, v2, ...}, {p1, p2, ...})
```

> gives a list of functions of the time.

```
SystemModelParametricSimulate(model, v, {tmin, tmax}, {p1, p2, ...})
```

> simulates from `tmin` to `tmax`. The time range may also stand behind the parameters.

A variable in the list of the parameters stands for its initial value.

The arguments `model`, `<|"key" -> value, ...|>` and `Method` are the ones of [SystemModelSimulate](SystemModelSimulate.md).

The function is part of the `matheclipse-model` module.

### Examples

```
>> CreateSystemModel("Decay", {x'(t) == -a*x(t), x(0) == 1}, t, <|"ParameterValues" -> {a -> 2}|>);

>> f = SystemModelParametricSimulate("Decay", x, {a, x}, 2)
ParametricFunction(<>)

>> f[1, 5][2]
0.676676
```

### Related terms 
[SystemModelSimulate](SystemModelSimulate.md), [ParametricNDSolveValue](ParametricNDSolveValue.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SystemModelParametricSimulate](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/SimulationFunctions.java#L354)
