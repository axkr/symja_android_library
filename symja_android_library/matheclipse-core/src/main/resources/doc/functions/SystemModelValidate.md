## SystemModelValidate

```
SystemModelValidate(model, requirement)
```

> simulates a model, checks a requirement for its variables, and gives a [SystemModelValidationData](SystemModelValidationData.md) object.

```
SystemModelValidate(model, requirement, <|"key" -> value, ...|>)
```

> simulates for uncertain values. The keys are

* `"ParameterValues"`, `"InitialValues"`, `"Inputs"` - lists of rules `name -> value`, where the value is described below
* `"SimulationInterval"` - `tmax` or `{tmin, tmax}`
* `"SimulationCount"` - the number of simulations with random values, `200` by default. If there are only lists of values with more combinations than this number, it chooses some of the combinations.
* `"MaxFailureIntervals"` - how many simulations with a failure are reported, `5` by default

```
SystemModelValidate(model, requirement, ..., "property")
```

> gives a property of the validation, or a list of properties for `{"property1", ...}`.

```
SystemModelValidate(sim, requirement, ...)
```

> checks a finished simulation.

A `requirement` is

* [SystemModelAlways](SystemModelAlways.md)`(t, statement)` or `SystemModelAlways(t, condition, statement)`
* [SystemModelEventually](SystemModelEventually.md)`(t, statement)` or `SystemModelEventually(t, condition, statement)`

A `statement` compares expressions of the time `t` and of variables `"v"[t]`. It may use `&&`, `||`, `!`, `Implies` and the operators [SystemModelSustain](SystemModelSustain.md), [SystemModelDelay](SystemModelDelay.md) and [SystemModelUntil](SystemModelUntil.md). A variable whose name is an identifier may be written as `v[t]`.

An uncertain value is

* `{c1, c2, ...}` - each of the values. All combinations of such lists are simulated, unless `"SimulationCount"` is a smaller number.
* `Interval({min, max})`, `CenteredInterval(...)`, `Around(...)` or a distribution - a random value
* a random process such as `WienerProcess()` - for an input only. `SamplingPeriod -> dt` sets the time between its samples, or the length of one step of a process with discrete times such as `DiscreteMarkovProcess`.
* `{name1, name2, ...} -> region` or `-> distribution` - random values for several names at once

The times at which a statement becomes true or false are searched between the steps of the simulation, so a violation shorter than a step is found. A statement can also be true or false at a single time: `{t1, t1}` in the failure intervals is such an instant.

There is a message and no result if a simulation breaks off before the end of its time range. An event of the model may end it.

The function is part of the `matheclipse-model` module.

### Examples

```
>> CreateSystemModel("Decay", {x'(t) == -a*x(t), x(0) == 1}, t, <|"ParameterValues" -> {a -> 1}|>);

>> SystemModelValidate("Decay", SystemModelAlways(t, "x"[t] > 1/2), "FirstFailureTime")
0.693147

>> SystemModelValidate("Decay", SystemModelAlways(t, "x"[t] > 1/4), <|"ParameterValues" -> {a -> {1, 2, 3, 4}}|>, {"SuccessProbability", "Configuration"})
{1/4,{<|a->2|>,<|a->3|>,<|a->4|>}}

>> SystemModelValidate("Decay", SystemModelEventually(t, "x"[t] < 1/2), <|"ParameterValues" -> {a -> Interval({1, 2})}, "SimulationCount" -> 20|>, "SuccessProbability")
1
```

### Related terms 
[SystemModelValidationData](SystemModelValidationData.md), [SystemModelAlways](SystemModelAlways.md), [SystemModelEventually](SystemModelEventually.md), [SystemModelSimulate](SystemModelSimulate.md), [SystemModelMeasurements](SystemModelMeasurements.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SystemModelValidate](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/AnalysisFunctions.java#L290)
