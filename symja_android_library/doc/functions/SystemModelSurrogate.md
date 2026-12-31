## SystemModelSurrogate

```
SystemModelSurrogate(...)
```

> is the approximation of a model which [SystemModelSurrogateTrain](SystemModelSurrogateTrain.md) gives.

```
surrogate({p1, p2, ...})
```

> gives the output as a function of the time for values of the parameters, or the list of these functions if there are several outputs.

```
surrogate("property")
```

> gives a property of the surrogate.

The properties are

* `"Outputs"`, `"ParameterRanges"`, `"SimulationInterval"`, `"InputModelName"`
* `"MAE"` - the largest absolute error in the simulations which weren't used for the fit
* `"RMSE"`, `"RRMSE"` - the root of the mean square of the errors, and this relative to the size of the output
* `"MAEPlot"`, `"RMSEPlot"`, `"RRMSEPlot"`
* `"ParametricFunction"` - a function of the parameters which gives the function of the time
* `"SystemModel"` - a new model with the same parameters and outputs, which can be exported or be a component
* `"Properties"` - the names of all properties

A surrogate can be used instead of a model in [SystemModelSimulate](SystemModelSimulate.md), [SystemModelPlot](SystemModelPlot.md), [SystemModelValidate](SystemModelValidate.md) and [SystemModelUncertaintyPlot](SystemModelUncertaintyPlot.md). It can't be used outside of the ranges of the parameters and the time it was made for.

The function is part of the `matheclipse-model` module.

### Related terms 
[SystemModelSurrogateTrain](SystemModelSurrogateTrain.md), [SystemModelSimulate](SystemModelSimulate.md), [SystemModel](SystemModel.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SystemModelSurrogate](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/DesignFunctions.java#L205)
