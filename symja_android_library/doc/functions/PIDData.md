## PIDData

```
PIDData(<|"name" -> value, ...|>)
```

> represents the controller which `PIDTune(system, spec, "PIDData")` found.

```
data("name")
```

> gives a value, `data({"name1", ...})` a list of values and `data("Properties")` the names.

`ConnectSystemModelController` accepts the object as a controller.

### Examples

```
>> d = PIDTune(TransferFunctionModel(1/(s + 1)^3, s), "PI", "PIDData");

>> d("IntegralTime")
3.023

>> d("Properties")
{Type,TuningRule,ProportionalGain,IntegralGain,IntegralTime,Feedback}
```

### Related terms 
[PIDTune](PIDTune.md), [SystemsModelControllerData](SystemsModelControllerData.md), [ConnectSystemModelController](ConnectSystemModelController.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PIDData](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/PIDTuning.java#L822)
