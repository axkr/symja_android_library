## CreateDataSystemModel

```
CreateDataSystemModel("name", {{t1, v1}, {t2, v2}, ...})
```

> creates a model with the output `y`, which is interpolated between the values `v1, v2, ...` at the times `t1, t2, ...`, and gives its [SystemModel](SystemModel.md) object. A row may have several values; then `y` is an array. Without the `"name"` a name is generated.

```
CreateDataSystemModel("name", {v1, v2, ...})
```

> uses the times `0, 1, 2, ...`, or the multiples of the option `SamplingPeriod`.

```
CreateDataSystemModel("name", data, "1D")
```

> creates a model with an input `u` and the output `y`; the first column has the values of `u`.

```
CreateDataSystemModel("name", f, tmin, tmax)
```

> samples the function `f`, by default at 101 times, otherwise with the `SamplingPeriod`.

The data may also be a `TimeSeries` or an `InterpolatingFunction`. The option `InterpolationOrder` is `0` for a constant signal between the samples, `1` for a linear and `2` or more for a smooth one. The default is `1` for samples and `3` for functions. Outside of the samples the first or last value is kept.

The model uses the block `CombiTimeTable` or `CombiTable1Ds` of the Modelica Standard Library.

The function is part of the `matheclipse-model` module.

### Examples

```
>> d = CreateDataSystemModel("Load", {{0, 1}, {2, 5}, {3, 4}})
SystemModel(Load)

>> d["ParameterValues"][[1]]
data.table->{{0.0,1.0},{2.0,5.0},{3.0,4.0}}
```

### Related terms 
[CreateSystemModel](CreateSystemModel.md), [ConnectSystemModelComponents](ConnectSystemModelComponents.md), [SystemModel](SystemModel.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of CreateDataSystemModel](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/SystemModelFunctions.java#L199)
