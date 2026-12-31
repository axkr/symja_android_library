## SystemModelSimulate

```
SystemModelSimulate(model)
```

> simulates a model for the time range of its simulation settings and gives a [SystemModelSimulationData](SystemModelSimulationData.md) object. Without a `"StopTime"` the simulation takes one unit of time.

```
SystemModelSimulate(model, tmax)

or

SystemModelSimulate(model, {tmin, tmax})
```

> simulates from `0` to `tmax`, or from `tmin` to `tmax`.

```
SystemModelSimulate(model, {v1, v2, ...}, {tmin, tmax})
```

> stores the variables `v1, v2, ...` only.

```
SystemModelSimulate(model, <|"key" -> {name -> value, ...}, ...|>)
```

> uses other values than the model. The time range may stand before the association. The keys are

* `"ParameterValues"` - values of parameters
* `"InitialValues"` - values of variables at the start
* `"Inputs"` - functions of the time, or constant values, for the inputs; the name may be the number of the input

A list `{c1, c2, ...}` as the value of a parameter or as an initial value gives a list of simulations, one for each element. For an array of parameters or variables, `"p" -> {3, 4}` gives the values of its elements, and a list of such lists gives a list of simulations.

The `model` is a [SystemModel](SystemModel.md) object, the name of a loaded model, a `StateSpaceModel` or a `TransferFunctionModel`. Names of variables and parameters are strings, or symbols if the name is an identifier. `"motor.w"` is the variable `w` of the component `motor`.

A variable without an initial value starts with its start value, or else with `0` or `False`. A state without a start value takes the one which gives a variable with `stateSelect=StateSelect.prefer` its start value, such as the level of a tank. An input without a value keeps its start value. Truth values are the numbers `1` and `0` in the result.

The option `Method` is `"DASSL"` or `"CVODES"` for a variable step size, `"Euler"`, `"Heun"` or `"RungeKutta"` for a fixed one, or a list such as `{"DASSL", "Tolerance" -> 10^-10}` and `{"RungeKutta", "StepSize" -> 0.01}`. All of them are integrated by [NDSolve](NDSolve.md); `{"NDSolve", opt -> value, ...}` sets its options.

The components of a model are loaded models, the tables of [CreateDataSystemModel](CreateDataSystemModel.md), or the most used components of the Modelica Standard Library, which `SystemModels("Modelica.*")` lists: signals in `Modelica.Blocks`, circuits in `Modelica.Electrical.Analog`, mechanics in `Modelica.Mechanics.Rotational` and `Modelica.Mechanics.Translational`, and heat flows in `Modelica.Thermal.HeatTransfer`. A circuit needs a `Ground`.

The elements of an array are variables with names such as `"x[2]"` or `"a[1,3]"`, and `"c[2].v"` is a variable of the second element of an array of components. The size of an array, the range of a loop and the condition of a component may depend on parameters. The equations are then made for the values of these parameters.

The function is part of the `matheclipse-model` module.

### Examples

```
>> CreateSystemModel("Decay", {x'(t) == -a*x(t), x(0) == 1}, t, <|"ParameterValues" -> {a -> 2}|>)
SystemModel(Decay)

>> sim = SystemModelSimulate("Decay", 3)
SystemModelSimulationData(Decay,{0.0,3.0},<>)

>> sim["x", 1]
0.135335

>> Map(Function(s, s["x", 1]), SystemModelSimulate("Decay", <|"ParameterValues" -> {a -> {1, 2, 3}}|>))
{0.367879,0.135335,0.0497871}
```

An array, a loop and a function:

```
>> ImportString("function square input Real x; output Real y; algorithm y := x^2; end square; model Chain parameter Integer n = 3; Real x[n](each start=1, each fixed=true); Real s = sum(square(x)); equation der(x[1]) = -x[1]; for i in 2:n loop der(x[i]) = x[i-1] - x[i]; end for; end Chain;", "MO")
{SystemModel(square),SystemModel(Chain)}

>> SystemModelSimulate("Chain", 1)[{"x[1]", "x[3]", "s"}, 1.0]
{0.367879,0.919699,1.52252}

>> SystemModelSimulate("Chain", 1, <|"ParameterValues" -> {"n" -> 2}|>)["s", 1.0]
0.676676
```

Other values for a whole array:

```
>> ImportString("model Line parameter Real c[2] = {1, 2}; Real y = c[1] + c[2]*time; end Line;", "MO")
SystemModel(Line)

>> SystemModelSimulate("Line", 1, <|"ParameterValues" -> {"c" -> {5, 7}}|>)["y", 1]
12.0
```

### Related terms 
[SystemModelSimulationData](SystemModelSimulationData.md), [SystemModelPlot](SystemModelPlot.md), [SystemModelParametricSimulate](SystemModelParametricSimulate.md), [CreateSystemModel](CreateSystemModel.md), [NDSolve](NDSolve.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SystemModelSimulate](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/SimulationFunctions.java#L309)
