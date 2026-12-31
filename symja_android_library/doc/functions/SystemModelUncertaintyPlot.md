## SystemModelUncertaintyPlot

```
SystemModelUncertaintyPlot(model, <|"key" -> value, ...|>)
```

> simulates a model many times with uncertain values and plots how the outputs spread.

The keys are

* `"ParameterValues"`, `"InitialValues"` - lists of rules `name -> value`. As in [SystemModelValidate](SystemModelValidate.md), an uncertain value is a list, an `Interval`, `CenteredInterval` or `Around`, a distribution, or a region for several names.
* `"Inputs"` - a function of the time, a list of functions, or a random process such as `WienerProcess()`
* `"Outputs"` - the variables to plot; by default the outputs of the model, or its states
* `"SimulationInterval"` - `tmax` or `{tmin, tmax}`
* `"SimulationCount"` - the number of simulations with random values, `200` by default
* `"SliceFunction"` - what is shown at each time:
  * `"Quantiles"` - the quantiles 0%, 25%, 50%, 75% and 100%, the default; or `{"Quantiles", {q1, ...}}`
  * `"MinMax"` - the smallest and the largest value
  * `"Confidence"` - the mean, and the range which contains 95% of normally distributed values; or `{"Confidence", {c1, ...}}`
  * a function, or a list of functions, of the list of the values

The options are

* `PlotLayout` - `"Association"` gives an association of the outputs and their plots
* `SamplingPeriod` - the time between the samples of a random input; for a process with discrete times such as `DiscreteMarkovProcess` the length of one step, `1` by default
* `Method` - the method of the simulations
* the options of [ListLinePlot](ListLinePlot.md)

A simulation which an event ends early counts only as long as it runs. A path of a random process is a function between its samples: linear, or constant for a process which jumps.

The function is part of the `matheclipse-model` module.

### Examples

```
>> CreateSystemModel("Decay", {x'(t) == -a*x(t), x(0) == 1}, t, <|"ParameterValues" -> {a -> 1}|>);

>> SystemModelUncertaintyPlot("Decay", <|"ParameterValues" -> {a -> NormalDistribution(1, 1/10)}, "SimulationInterval" -> 3|>)

>> SystemModelUncertaintyPlot("Decay", <|"ParameterValues" -> {a -> Interval({1, 2})}, "SliceFunction" -> "MinMax"|>)
```

### Related terms 
[SystemModelValidate](SystemModelValidate.md), [SystemModelPlot](SystemModelPlot.md), [SystemModelSimulate](SystemModelSimulate.md), [SystemModelCalibrate](SystemModelCalibrate.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SystemModelUncertaintyPlot](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/DesignFunctions.java#L262)
