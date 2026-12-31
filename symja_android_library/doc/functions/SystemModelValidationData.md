## SystemModelValidationData

```
SystemModelValidationData(...)
```

> is the result of [SystemModelValidate](SystemModelValidate.md).

```
data["property"]
```

> gives a property of the validation.

```
data["property", i]
```

> gives a property for the simulation number `i` of the ones which are reported to fail.

`"Properties"` gives the list of the properties:

* `"SuccessProbability"` - the part of the simulations which satisfy the requirement
* `"SimulationCount"`, `"SimulationInterval"`
* `"FailureIntervals"` - for each simulation which fails, the intervals of the time in which the statement doesn't hold
* `"FirstFailureTime"` - the start of the earliest one of them
* `"Configuration"` - for each simulation which fails, an association with the uncertain values
* `"FailurePlot"` - the variables of the requirement, with the intervals marked
* `"FailureIntervalsPlot"` - the intervals over the time
* `"Summary"` - an association of the requirement and the main properties

The function is part of the `matheclipse-model` module.

### Examples

```
>> CreateSystemModel("Swing", {x''(t) == -x(t), x(0) == 0, x'(0) == 1}, t);

>> data = SystemModelValidate("Swing", SystemModelAlways(t, "x"[t] < 1/2), <|"SimulationInterval" -> 4|>)
SystemModelValidationData(0,<>)

>> data["FailureIntervals"]
{{{0.523599,2.61799}}}

>> data["FirstFailureTime"]
0.523599
```

### Related terms 
[SystemModelValidate](SystemModelValidate.md), [SystemModelSimulationData](SystemModelSimulationData.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SystemModelValidationData](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/AnalysisFunctions.java#L348)
