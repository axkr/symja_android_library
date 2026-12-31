## SystemModelCalibrate

```
SystemModelCalibrate(<|x1 -> data1, x2 -> data2, ...|>, model, {p1, p2, ...})
```

> finds the values of the parameters `p1, p2, ...` for which the simulated variables `x1, x2, ...` fit the data best, and gives a new model with these values.

```
SystemModelCalibrate(data, {model, constraints}, {{p1, start1}, ...})
```

> keeps constraints of the parameters, and starts the search at the given values. Without a start value the search starts at the value in the model. A start value near the expected size of the parameter is better than `0`.

```
SystemModelCalibrate(data, model, parameters, <|"key" -> value, ...|>, "property")
```

> uses other settings, and gives a property of the calibration, or a list of properties for `{"property1", ...}`.

The `data` of a variable is a list `{{t1, v1}, {t2, v2}, ...}` or a `TimeSeries`. The constraints are equations and inequalities joined with `&&`. The sum of the squares of the residuals is minimized, starting from the given values, so that only a local minimum may be found.

The keys of the settings are

* `"SimulationInterval"` - `tmax` or `{tmin, tmax}`; by default the simulation ends with the data
* `"ParameterValues"`, `"InitialValues"`, `"Inputs"` - values for the simulations which aren't changed by the calibration, and which the new model doesn't get
* `"Weights"` - a list with a weight for each variable
* `"CalibratedModelName"` - the name of the new model; `None` changes the model itself

Some of the properties are

* `"CalibratedParameters"`, `"InitialCalibrationParameters"` - rules for the parameters
* `"CalibratedModel"`, `"CalibratedModelName"`, `"CalibratedSimulationData"`
* `"ParameterConfidence"` - estimate, standard error and confidence interval of each parameter
* `"CorrelationMatrix"`
* `"MSE"`, `"RMSE"`, `"RRMSE"` - the mean square of the residuals, its root, and the root relative to the size of the data
* `"CalibrationDataResiduals"`, `"StandardizedResiduals"`
* `"MeanPredictionBands"`, `"SinglePredictionBands"` - functions of the time for the limits of the predictions
* `"MeanPredictionBandsPlot"`, `"SinglePredictionBandsPlot"`
* `"Properties"` - the names of all properties

A property which belongs to a variable is an association with the variables as keys. The confidence intervals are the ones of a linear approximation at the best values; they don't take constraints into account. They are `Missing("NotAvailable")` if the data don't determine the parameters. A parameter whose bounds are equal counts as known.

The options are

* `ConfidenceLevel` - `0.95` by default
* `ValidationSet` - other data as an association, or `Scaled(f)` to leave out the part `f` of the data. The properties with `"Validation"` in their names use it.
* `VarianceEstimatorFunction` - a function of the residuals and the weights
* `FitRegularization` - `{"Tikhonov", c}` adds `c` times the sum of the squares of the parameters
* `Method` - the method of the simulations

The function is part of the `matheclipse-model` module.

### Examples

```
>> CreateSystemModel("Decay", {x'(t) == -a*x(t), x(0) == 3}, t, <|"ParameterValues" -> {a -> 1}|>);

>> data = {{0, 3.01}, {1, 0.42}, {2, 0.04}, {3, 0.02}};

>> SystemModelCalibrate(<|"x" -> data|>, "Decay", {a}, "CalibratedParameters")
{a->1.97615}

>> SystemModelCalibrate(<|"x" -> data|>, {"Decay", a <= 3/2}, {a}, "CalibratedParameters")
{a->1.5}

>> SystemModelCalibrate(<|"x" -> data|>, "Decay", {a}, <|"CalibratedModelName" -> "Fitted"|>)
SystemModel(Fitted)
```

### Related terms 
[SystemModelSimulate](SystemModelSimulate.md), [SystemModelSimulateSensitivity](SystemModelSimulateSensitivity.md), [SystemModelUncertaintyPlot](SystemModelUncertaintyPlot.md), [SetSystemModel](SetSystemModel.md), `NonlinearModelFit`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SystemModelCalibrate](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/DesignFunctions.java#L120)
