## SystemModelPlot

```
SystemModelPlot(sim)
```

> plots the outputs of a [SystemModelSimulationData](SystemModelSimulationData.md) object, or its states if the model has no outputs.

```
SystemModelPlot(sim, {v1, v2, ...})
```

> plots the variables `v1, v2, ...`. `All` stands for all variables. For a simulation of [SystemModelSimulateSensitivity](SystemModelSimulateSensitivity.md), `{"v", "p"}` is the derivative of the variable `v` with respect to the parameter `p`, and `{"v", "p", d}` shows `v` with the bounds for a change of `p` by the fraction `d`.

```
SystemModelPlot(sim, {v1, v2, ...}, {tmin, tmax})
```

> plots the time range from `tmin` to `tmax`.

```
SystemModelPlot({sim1, sim2, ...}, ...)
```

> plots several simulations. The number of the simulation stands behind the name of a variable.

```
SystemModelPlot(model, ...)

or

SystemModelPlot({model, arg1, arg2, ...}, ...)
```

> simulates the model first, in the second form with `SystemModelSimulate(model, arg1, arg2, ...)`.

The options are the ones of [Plot](Plot.md).

The function is part of the `matheclipse-model` module.

### Examples

```
>> CreateSystemModel("Swing", {x''(t) == -k*x(t), x(0) == 1, x'(0) == 0}, t, <|"ParameterValues" -> {k -> 4}|>);

>> SystemModelPlot(SystemModelSimulate("Swing", 5), {"x"}, PlotLabel -> "Position")

>> SystemModelPlot(SystemModelSimulate("Swing", 5, <|"ParameterValues" -> {k -> {1, 4}}|>), "x")
```

### Related terms 
[SystemModelSimulate](SystemModelSimulate.md), [SystemModelSimulationData](SystemModelSimulationData.md), [SystemModelSimulateSensitivity](SystemModelSimulateSensitivity.md), [Plot](Plot.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SystemModelPlot](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/SimulationFunctions.java#L401)
