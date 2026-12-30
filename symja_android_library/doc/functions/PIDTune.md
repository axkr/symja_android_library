## PIDTune

```
PIDTune(system)
```

> gives a PI controller for a continuous-time system with one input and one output.

```
PIDTune(system, "type")
```

> gives a controller of the type `"P"`, `"PI"`, `"PD"` or `"PID"`. The derivative part of `"PDF"` and `"PIDF"` has a filter with a tenth of the derivative time as time constant.

```
PIDTune(system, {"type", "rule"})
```

> uses a tuning rule.

```
PIDTune(system, {"type", "rule"}, "property")
```

> gives a property or a list of properties.

The controller is `kp + ki/s + kd*s`, which gets the difference of the reference and the output. The system is a `TransferFunctionModel`, which may have a delay, or a state-space model. A nonlinear one is approximated at its operating values.

The rules are

* `"ZieglerNichols"` - by the gain at which a proportional feedback starts to oscillate. If the closed loop is stable for every gain, by the delay and the slope of the step response.
* `"CohenCoon"`, `"ChienHronesReswick"` (without overshoot), `"AMIGO"` and `"SIMC"` - by the step response. `"AMIGO"` has only the types with an integral part, and `"SIMC"` has no derivative part.
* `Automatic` - `"ZieglerNichols"`, or `"SIMC"` for a system without a delay such as `1/(s+1)`. A derivative time of a system without a delay is a quarter of the integral time. If the closed loop isn't stable, as it may be for a system with a resonance, the gain is halved until the closed loop is stable with the double gain as well. In these cases `"TuningRule"` is `"Automatic"`.

A named rule isn't changed; if its closed loop isn't stable, a message is given.

The delay is the time at which the tangent at the steepest point of the step response cuts the time axis.

The properties are

* `"Feedback"` - the controller as a `TransferFunctionModel` (default)
* `"PIDData"` - an object with the following values
* `"Type"`, `"TuningRule"`, `"ProportionalGain"`, `"IntegralGain"`, `"IntegralTime"`, `"DerivativeGain"`, `"DerivativeTime"`, `"FilterTime"`
* `"ReferenceOutput"`, `"DisturbanceOutput"` - the closed loop from the reference or from a disturbance of the input to the output

A system which is not stable, and a discrete-time system, are not supported.

### Examples

```
>> plant = TransferFunctionModel(1/(s + 1)^3, s);

>> PIDTune(plant)
TransferFunctionModel({{{1.19087+3.6*s}},s},s)

>> PIDTune(plant, {"PID", "CohenCoon"})
TransferFunctionModel({{{3.49837+6.36572*s+1.79342*s^2}},s},s)

>> PIDTune(plant, "PIDF", {"TuningRule", "ProportionalGain", "FilterTime"})
{ZieglerNichols,4.8,0.045345}
```

Close the loop of a system model:

```
>> ConnectSystemModelController("Loop", plant, PIDTune(plant, "PI", "PIDData"))
SystemModel(Loop)
```

### Related terms 
[PIDData](PIDData.md), [ConnectSystemModelController](ConnectSystemModelController.md), `TransferFunctionModel`, [StateSpaceModel](StateSpaceModel.md), [NonlinearStateSpaceModel](NonlinearStateSpaceModel.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of PIDTune](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/PIDTuning.java#L691)
