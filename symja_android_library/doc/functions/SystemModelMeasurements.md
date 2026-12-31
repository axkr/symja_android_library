## SystemModelMeasurements

```
SystemModelMeasurements(system)
```

> gives an association of measurements of the response of a system to a step of its input from `0` to `1` at the start.

```
SystemModelMeasurements(system, "property")

or

SystemModelMeasurements(system, {"property1", "property2", ...})
```

> gives certain measurements.

```
SystemModelMeasurements(sim, ...)
```

> measures the outputs of a [SystemModelSimulationData](SystemModelSimulationData.md) object, or its states if the model has no outputs.

The `system` is a model, or an association with the keys `"Model"`, `"SimulationInterval"`, `"Inputs"` and `"Outputs"`; the last two are lists of the names to use. With several inputs or outputs the result is an association with a key for each of them, the input before the output.

The properties are

* `"RiseTime"` - from 10 % to 90 % of the change from the initial to the final value
* `"DelayTime"` - until 50 % of this change
* `"SettlingTime"` - the response stays within 2 % of the change around the final value
* `"TransientTime"` - the response stays within 2 % of the largest deviation around the final value
* `"InitialValue"`, `"FinalValue"` - the final value is the value at the end of the simulation
* `"MinValue"`, `"MinValueTime"`, `"MaxValue"`, `"MaxValueTime"`
* `"MaxOvershootPercent"`, `"MaxUndershootPercent"` - relative to the change
* `"SettlingMinValue"`, `"SettlingMaxValue"` - the least and the largest value after the response has risen
* `"Response"`, `"Plot"` - the response as a function of the time, and its plot

The measurements which are relative to the change are `Indeterminate` if the response goes back to its initial value. A simulation which breaks off before the end of its time range isn't measured.

The option `Method` changes the limits: `Method -> {"RiseTimeLowerThreshold" -> 0.1, "RiseTimeUpperThreshold" -> 0.9, "DelayTimeThreshold" -> 0.5, "SettlingTimeThreshold" -> 0.02}`.

A `StateSpaceModel` or `TransferFunctionModel` is simulated until it has settled, if it is stable, and has to be given a `"SimulationInterval"` otherwise. Units aren't supported.

The function is part of the `matheclipse-model` module.

### Examples

```
>> SystemModelMeasurements(TransferFunctionModel({{{4}}, s^2 + 2*s + 4}, s), {"MaxValueTime", "MaxOvershootPercent"})
{1.8138,16.30335}

>> SystemModelMeasurements(TransferFunctionModel({{{1}}, s + 2}, s), "RiseTime")
1.09861
```

### Related terms 
[SystemModelSimulate](SystemModelSimulate.md), [SystemModelSimulationData](SystemModelSimulationData.md), [SystemModelValidate](SystemModelValidate.md), `TransferFunctionModel`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SystemModelMeasurements](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/AnalysisFunctions.java#L252)
