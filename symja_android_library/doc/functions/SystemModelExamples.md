## SystemModelExamples

```
SystemModelExamples("Models")
```

> gives a list of small example models.

```
SystemModelExamples("Models", pattern)
```

> gives the examples whose names match a string pattern.

`SystemModelExamples()` gives the same list; there is no window to browse the examples. An example is loaded when it is used first. The names begin with `ExampleModels.`, which can't be left out.

The function is part of the `matheclipse-model` module.

### Examples

```
>> SystemModelExamples("Models", "*Pend*")
{SystemModel(ExampleModels.Pendulum)}

>> SystemModel("ExampleModels.Pendulum")["Description"]
A pendulum with friction

>> SystemModelPlot("ExampleModels.Pendulum")
```

### Related terms 
[SystemModels](SystemModels.md), [SystemModel](SystemModel.md), [SystemModelSimulate](SystemModelSimulate.md), [SystemModelPlot](SystemModelPlot.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SystemModelExamples](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/DesignFunctions.java#L150)
