## SystemModels

```
SystemModels()
```

> gives the list of the loaded models.

```
SystemModels(pattern)
```

> gives the models whose names match the string `pattern`. If the pattern starts with `"Modelica"`, the built-in components of the Modelica Standard Library are listed, too.

```
SystemModels(pattern, "kind")
```

> gives only the models of a kind such as `"model"`, `"block"` or `"package"`.

`DeleteObject(model)` removes a model.

The function is part of the `matheclipse-model` module.

### Examples

```
>> CreateSystemModel("Lab.Tank", {h'(t) == -h(t)}, t); CreateSystemModel("Rest", {x'(t) == 0}, t); SystemModels("Lab.*")
{SystemModel(Lab.Tank)}

>> SystemModels("Modelica.Thermal.HeatTransfer.Sensors.*")
{SystemModel(Modelica.Thermal.HeatTransfer.Sensors.TemperatureSensor),SystemModel(Modelica.Thermal.HeatTransfer.Sensors.HeatFlowSensor)}
```

### Related terms 
[SystemModel](SystemModel.md), [CreateSystemModel](CreateSystemModel.md), [SetSystemModel](SetSystemModel.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SystemModels](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/SystemModelFunctions.java#L433)
