## SystemsModelControllerData

```
SystemsModelControllerData(<|"name" -> value, ...|>)
```

> represents a controller of a system.

```
data("name")
```

> gives a value, `data({"name1", ...})` a list of values and `data("Properties")` the names.

[ConnectSystemModelController](ConnectSystemModelController.md) uses the values `"Feedback"`, `"Feedforward"`, `"FeedbackGains"`, `"FeedbackInput"` and `"MeasuredOutput"`.

### Examples

```
>> c = SystemsModelControllerData(<|"Feedback" -> TransferFunctionModel(2 + 1/s, s), "Feedforward" -> None|>);

>> c("Properties")
{Feedback,Feedforward}

>> c("Feedback")
TransferFunctionModel({{{1+2*s}},s},s)
```

### Related terms 
[ConnectSystemModelController](ConnectSystemModelController.md), [PIDTune](PIDTune.md), [PIDData](PIDData.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SystemsModelControllerData](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/PIDTuning.java#L822)
