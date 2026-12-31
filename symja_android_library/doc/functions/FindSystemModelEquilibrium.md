## FindSystemModelEquilibrium

```
FindSystemModelEquilibrium(model)
```

> searches values of the variables at which all states keep their values, and gives them as `{{{x1, v1}, ...}, {{u1, w1}, ...}, {{y1, z1}, ...}}` for the states, the inputs and the outputs.

```
FindSystemModelEquilibrium(model, {var1 == val1, var2 == val2, ...})
```

> searches an equilibrium at which the variables have the given values. A rule `var1 -> val1` is the same as `var1 == val1`.

```
FindSystemModelEquilibrium(model, constraints, {{{x1, x10}, ...}, {{u1, u10}, ...}, {{y1, y10}, ...}})
```

> starts the search at the given values. The constraints may be left out. Any of the three lists may be empty.

The `model` is a [SystemModel](SystemModel.md) object, the name of a loaded model, a `StateSpaceModel` or a `TransferFunctionModel`. Names of variables are strings, or symbols if the name is an identifier.

The search starts at the initial values of the model, and at the start values of the inputs. A model can have several equilibria; the result is one near the start. If there are fewer equations than unknown values, for example because an input is free, the states and the inputs are changed together, as little as possible. Give a constraint for each input to keep its value.

If no equilibrium is found, there is a message and the input is returned unevaluated.

The function is part of the `matheclipse-model` module.

### Examples

```
>> CreateSystemModel("Tank", {a*h'(t) == q(t) - k*Sqrt(h(t)), h(0) == 1}, t, {q \[Element] "Modelica.Blocks.Interfaces.RealInput"}, <|"ParameterValues" -> {k -> 2, a -> 3}|>)
SystemModel(Tank)

>> FindSystemModelEquilibrium("Tank", {"q" == 3})
{{{h,2.25}},{{q,3}},{}}

>> FindSystemModelEquilibrium("Tank", {"h" == 4})
{{{h,4.0}},{{q,4.0}},{}}
```

### Related terms 
[SystemModelLinearize](SystemModelLinearize.md), [SystemModelSimulate](SystemModelSimulate.md), [CreateSystemModel](CreateSystemModel.md), [FindRoot](FindRoot.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of FindSystemModelEquilibrium](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/AnalysisFunctions.java#L65)
