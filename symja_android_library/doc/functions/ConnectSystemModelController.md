## ConnectSystemModelController

```
ConnectSystemModelController(model, controller)
```

> gives a new model in which the controller sets the inputs of the model.

```
ConnectSystemModelController("NewModel", model, controller)
```

> gives the new model a name, which can't be the one of `model` or of its parts.

A `controller` is

* a `TransferFunctionModel`, a state-space model, the `PIDData` of [PIDTune](PIDTune.md) or a number: the controller gets the difference of the reference and the measured output
* `SystemsModelControllerData(<|"Feedback" -> c, "Feedforward" -> f|>)`: the input is `f(ref) - c(out)`. Without `"Feedforward"` it is `c(ref - out)`.
* a matrix `k` with a row for each input and a column for each state, or `SystemsModelControllerData(<|"FeedbackGains" -> k|>)`: the input is `ref - k.states`

The controller can't contain the derivative of its input; use a filter such as the one of `PIDTune(system, "PIDF")`.

`"FeedbackInput"` and `"MeasuredOutput"` in the association choose some of the inputs and outputs of the model.

The new model has the inputs `ref`, `ctrlDist` - a disturbance which is added to the signal of the controller - and `sensNoise` - an error of the measurement - and the output `out`. Several signals are numbered, for example `ref_1`. The parts are the components `plant`, `controller` and `feedforward`.

The function is part of the `matheclipse-model` module.

### Examples

```
>> plant = TransferFunctionModel({{1/(s + 1)}}, s);

>> ConnectSystemModelController("Loop", plant, TransferFunctionModel({{4 + 4/s}}, s))
SystemModel(Loop)

>> SystemModelSimulate("Loop", 3, <|"Inputs" -> {"ref" -> 1, "ctrlDist" -> 0, "sensNoise" -> 0}|>)["out", 3.0]
0.999994
```

### Related terms 
[PIDTune](PIDTune.md), [SystemsModelControllerData](SystemsModelControllerData.md), [ConnectSystemModelComponents](ConnectSystemModelComponents.md), [SystemModelLinearize](SystemModelLinearize.md), [SystemModelMeasurements](SystemModelMeasurements.md), [SystemModelSimulate](SystemModelSimulate.md), `TransferFunctionModel`, [StateSpaceModel](StateSpaceModel.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ConnectSystemModelController](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/DesignFunctions.java#L89)
