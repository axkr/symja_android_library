## SystemModelSurrogateTrain

```
SystemModelSurrogateTrain(model, <|"ParameterValues" -> {p -> values, ...}, ...|>)
```

> simulates a model for many values of its parameters and gives a [SystemModelSurrogate](SystemModelSurrogate.md): a fast approximation of the outputs as functions of the time and the parameters.

```
SystemModelSurrogateTrain(model, <|...|>, "property")
```

> gives a property of the surrogate, or a list of properties for `{"property1", ...}`.

The keys are

* `"ParameterValues"`, `"InitialValues"` - rules with an uncertain value as in [SystemModelValidate](SystemModelValidate.md): a list, an interval or a distribution
* `"Inputs"` - functions of the time, which are the same in all simulations
* `"Outputs"` - the approximated variables; by default the outputs of the model, or its states
* `"SimulationInterval"` - `tmax` or `{tmin, tmax}`
* `"SimulationCount"` - the number of simulations with random values, `200` by default. The ends of an interval are among them.

At each of many times, which are chosen so that the outputs can be interpolated between them, an output is a polynomial of the parameters. The degree is the one with the smallest error in the simulations which aren't used for the fit. `ValidationSet -> Scaled(f)` sets their part, `Scaled(1/5)` by default, and `ValidationSet -> {k, Scaled(f)}` repeats this for `k` random choices.

This works well for outputs which depend smoothly on the parameters. An output which jumps at times which depend on the parameters, such as the speed of a bouncing ball, isn't approximated well; the property `"RRMSE"` tells the error, also the one between these times.

The function is part of the `matheclipse-model` module.

### Examples

```
>> CreateSystemModel("Decay", {x'(t) == -a*x(t), x(0) == 1}, t, <|"ParameterValues" -> {a -> 1}, "SimulationSettings" -> {"StopTime" -> 2}|>);

>> s = SystemModelSurrogateTrain("Decay", <|"ParameterValues" -> {a -> Range(1.0, 2.0, 0.05)}|>)
SystemModelSurrogate(Decay,{x},<>)

>> SystemModelSimulate(s, <|"ParameterValues" -> {a -> 1.5}|>)["x", 1.0]
0.22313
```

### Related terms 
[SystemModelSurrogate](SystemModelSurrogate.md), [SystemModelSimulate](SystemModelSimulate.md), [SystemModelParametricSimulate](SystemModelParametricSimulate.md), [SystemModelUncertaintyPlot](SystemModelUncertaintyPlot.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SystemModelSurrogateTrain](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/DesignFunctions.java#L228)
