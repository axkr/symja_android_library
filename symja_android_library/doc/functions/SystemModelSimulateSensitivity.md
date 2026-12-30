## SystemModelSimulateSensitivity

```
SystemModelSimulateSensitivity(model, {p1, p2, ...})
```

> simulates a model like [SystemModelSimulate](SystemModelSimulate.md), together with the derivatives of the variables with respect to the parameters `p1, p2, ...`.

```
SystemModelSimulateSensitivity(model, tmax, {p1, p2, ...})

or

SystemModelSimulateSensitivity(model, {tmin, tmax}, {p1, p2, ...})
```

> simulates from `0` to `tmax`, or from `tmin` to `tmax`.

```
SystemModelSimulateSensitivity(model, {v1, v2, ...}, {tmin, tmax}, {p1, p2, ...}, <|"key" -> {name -> value, ...}, ...|>)
```

> stores the variables `v1, v2, ...` only, and uses other values than the model. The keys are the ones of `SystemModelSimulate`.

The result is a [SystemModelSimulationData](SystemModelSimulationData.md) object `sim` with

* `sim[{{"v", "p"}}]` - the function of the time for the derivative of the variable `v` with respect to the parameter `p`
* `sim[{{"v1", "p1"}, {"v2", "p2"}, ...}, t]` - the values at the time `t`
* `sim["SensitivityNames"]`, `sim["SensitivityValues"]`

[SystemModelPlot](SystemModelPlot.md) plots such derivatives.

The derivatives are the solutions of the variational equations, and don't need simulations with changed parameters. Initial values and other parameters which depend on a parameter are taken into account, and so is the change of the time at which an event happens or an expression such as `If(x(t) < p, ...)` changes its branch. The derivatives of Boolean and integer variables aren't available.

If a parameter in the list is defined by another one, such as `c = a + 1`, the derivative with respect to `a` includes the change of `c`, whether or not `c` is in the list.

There is a message and no result if

* a state stays between two branches of its rate, as with `x'(t) == If(x(t) > 1, -1, 1)`
* the equations contain `Floor` or a similar function of a variable or a parameter
* the start value which a parameter changes is a point where the rates have no finite slope

The function is part of the `matheclipse-model` module.

### Examples

```
>> CreateSystemModel("Decay", {x'(t) == -a*x(t), x(0) == 1}, t, <|"ParameterValues" -> {a -> 2}|>);

>> sim = SystemModelSimulateSensitivity("Decay", 3, {"a"})
SystemModelSimulationData(Decay,{0.0,3.0},<>)

>> sim["SensitivityNames"]
{{x,a}}

>> sim[{{"x", "a"}}, 1]
{-0.135335}

>> N(D(Exp(-a*t), a) /. {a -> 2, t -> 1})
-0.135335

>> SystemModelPlot(sim, {"x", {"x", "a"}})
```

### Related terms 
[SystemModelSimulate](SystemModelSimulate.md), [SystemModelSimulationData](SystemModelSimulationData.md), [SystemModelPlot](SystemModelPlot.md), [SystemModelParametricSimulate](SystemModelParametricSimulate.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SystemModelSimulateSensitivity](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/AnalysisFunctions.java#L209)
