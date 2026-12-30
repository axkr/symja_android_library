## SetSystemModel

```
SetSystemModel(model, <|"key" -> value, ...|>)
```

> changes the loaded [SystemModel](SystemModel.md) and gives its object.

The keys are:

* `"ParameterValues"`, `"InitialValues"` - rules for parameters and for the start values of variables
* `"SimulationSettings"` - rules for `"StartTime"`, `"StopTime"`, `"Tolerance"`, `"StepSize"` or `"InterpolationPoints"`
* `"Description"`
* `"ModelName"` - the old name goes on referring to the model
* `"Reliability"`, `"ComponentReliability"` - the distribution of the lifetime, see [SystemModelReliability](SystemModelReliability.md)
* the name of a variable or parameter, which sets its start value or value

A parameter or variable of an extended model gets its value in the `extends` clause; the extended model doesn't change.

A model which was loaded from Modelica source code is written anew when it is changed: its comments, its annotations except for the simulation settings, and the descriptions of its variables are lost. Source code which wasn't read completely can't be changed.

The function is part of the `matheclipse-model` module.

### Examples

```
>> m = CreateSystemModel("Decay", {x'(t) == -a*x(t)}, t, <|"ParameterValues" -> {a -> 1}|>); SetSystemModel(m, {"a" -> 5, "x" -> 2})
SystemModel(Decay)

>> {m["ParameterValues"], m["InitialValues"]}
{{a->5},{x->2}}
```

### Related terms 
[SystemModel](SystemModel.md), [CreateSystemModel](CreateSystemModel.md), [SystemModels](SystemModels.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SetSystemModel](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/SystemModelFunctions.java#L468)
