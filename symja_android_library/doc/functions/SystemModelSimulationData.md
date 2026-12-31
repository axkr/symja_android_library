## SystemModelSimulationData

```
SystemModelSimulationData(...)
```

> is the result of [SystemModelSimulate](SystemModelSimulate.md) and [SystemModelSimulateSensitivity](SystemModelSimulateSensitivity.md).

```
sim["name"]
```

> gives the function of the time for a variable, or the value of a parameter.

```
sim["name", t]

or

sim[{"name1", "name2", ...}, t]
```

> gives the values at the time `t`, or at a list of times. The values are `True` or `False` for a Boolean variable, integers for an Integer one, and machine numbers for a Real one.

```
sim["property"]
```

> gives a property of the simulation.

```
sim[{"property", pattern}]
```

> gives the elements of a list property whose names match the string `pattern`.

A name is a string, or a symbol if it is an identifier. The name of an array stands for all of its elements. `SystemModelPlot` shows the values `0` and `1` for a Boolean variable. `sim["x"']` is the derivative of `x`.

`"Properties"` gives the list of the properties:

* `"Model"`, `"ModelName"`
* `"VariableNames"`, `"StateVariables"`, `"VariableValues"` - `sim["VariableValues", t]` gives the values at the time `t`
* `"ParameterNames"`, `"ParameterValues"`
* `"SimulationInterval"`, `"SimulationLength"`
* `"Events"`, `"NumberOfEvents"` - the times of the `when` equations of the model
* `"Samples"` - the times of the steps
* `"RawData"` - `sim["RawData", {"x", "y"}]` gives a list `{{t1, x1}, {t2, x2}, ...}` for each variable
* `"SensitivityNames"`, `"SensitivityValues"` - the pairs `{variable, parameter}` of [SystemModelSimulateSensitivity](SystemModelSimulateSensitivity.md) and their functions; `sim[{{"x", "p"}}, t]` gives a value

The function is part of the `matheclipse-model` module.

### Examples

```
>> CreateSystemModel("Fall", {h'(t) == v(t), v'(t) == -10, h(0) == 5, v(0) == 0, WhenEvent(h(t) <= 0, v(t) -> -v(t)/2)}, t);

>> sim = SystemModelSimulate("Fall", 1.5)
SystemModelSimulationData(Fall,{0.0,1.5},<>)

>> sim["Events"]
{1.0}

>> sim[{"h", "v"}, 0.5]
{3.75,-5.0}
```

### Related terms 
[SystemModelSimulate](SystemModelSimulate.md), [SystemModelPlot](SystemModelPlot.md), [SystemModel](SystemModel.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SystemModelSimulationData](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/SimulationFunctions.java#L327)
