## SystemModelLinearize

```
SystemModelLinearize(model)
```

> linearizes a model at an equilibrium, which is searched like with [FindSystemModelEquilibrium](FindSystemModelEquilibrium.md), and gives a `StateSpaceModel`.

```
SystemModelLinearize(model, point)
```

> linearizes at an operating point. The `point` is one of

* `"EquilibriumValues"` - an equilibrium near the initial values
* `"InitialValues"` - the initial values of the model. If the equations have several solutions, it is the one which [SystemModelSimulate](SystemModelSimulate.md) follows.
* `sim` or `{sim, "StopTime"}` - the end of a [SystemModelSimulationData](SystemModelSimulationData.md) object
* `{sim, "StartTime"}` or `{sim, time}` - another time of the simulation. The parameters have the values of the simulation.
* `{{{x1, x10}, ...}, {{u1, u10}, ...}}` - values of the states and of the inputs. If some are missing, they are chosen such that the point is an equilibrium.

The result is `StateSpaceModel({a, b, c, d}, {{x1, x10}, ...}, {{u1, u10}, ...}, {{y1, y10}, ...})` with the values at the operating point. The names of the variables are strings. The states of a model without outputs take the place of the outputs, and the result has the matrices `{a, b}` only.

Algebraic equations are eliminated. An `If` expression, `Abs`, `Max` and similar functions are replaced by the branch which holds at the operating point. Events are left out. The options `Method` and `ProgressReporting` are accepted and have no effect.

The function is part of the `matheclipse-model` module.

### Examples

```
>> CreateSystemModel("Tank", {a*h'(t) == q(t) - k*Sqrt(h(t)), h(0) == 1}, t, {q \[Element] "Modelica.Blocks.Interfaces.RealInput"}, <|"ParameterValues" -> {k -> 2, a -> 3}|>);

>> SystemModelLinearize("Tank", {{}, {{"q", 3}}})
StateSpaceModel({{{-0.222222}},{{0.333333}}},{{h,2.25}},{{q,3}},{{h,2.25}})

>> SystemModelLinearize("Tank", "InitialValues")
StateSpaceModel({{{-1/3}},{{1/3}}},{{h,1}},{{q,0}},{{h,1}})
```

### Related terms 
[FindSystemModelEquilibrium](FindSystemModelEquilibrium.md), [SystemModelSimulate](SystemModelSimulate.md), [SystemModel](SystemModel.md), [StateSpaceModel](StateSpaceModel.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SystemModelLinearize](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/AnalysisFunctions.java#L136)
