## CreateSystemModel

```
CreateSystemModel(equations, t)
```

> creates a model from the differential and algebraic `equations` with the time variable `t` and gives its [SystemModel](SystemModel.md) object. The equations may contain initial conditions such as `x(0)==1`, derivatives of any order and `WhenEvent`.

```
CreateSystemModel("name", equations, t)
```

> gives the model a name. A name such as `"Library.Motor"` puts it in a package. A model with the same name is replaced.

```
CreateSystemModel("name", equations, t, {x1 ∈ type1, x2 ∈ type2, ...})
```

> declares the variables or parameters with types such as `"Real"`, `"Integer"`, `"Modelica.Units.SI.Length"`, `"Modelica.Blocks.Interfaces.RealInput"` or `"Modelica.Blocks.Interfaces.RealOutput"`.

```
CreateSystemModel("name", equations, t, <|"key" -> value, ...|>)
```

> uses the values for the keys `"ParameterValues"`, `"InitialValues"`, `"DiscreteVariables"` and `"SimulationSettings"`.

```
CreateSystemModel("name", system)
```

> creates a model from a continuous-time `StateSpaceModel`, `TransferFunctionModel`, `NonlinearStateSpaceModel` or `AffineStateSpaceModel`.

Symbols which are not functions of the time are parameters. The simulation settings are `"StartTime"`, `"StopTime"`, `"Tolerance"`, `"StepSize"` and `"InterpolationPoints"`.

An input without a Modelica form prints a message and stays unevaluated. `"ExtendsModels"` isn't supported. The condition of a `WhenEvent` has to be an inequality or a period such as `Mod(t, 2)==0`; for `x(t)==c` the direction of the crossing isn't known.

`"InitialValues" -> {x(t)->1, x'(t)->3}` gives the start values of a variable and of its derivative. A variable without a given type is a `"Boolean"` one if its start value or an event gives it a truth value.

The function is part of the `matheclipse-model` module.

### Examples

```
>> m = CreateSystemModel("Cooling", {temp'(t) == -k*(temp(t)-20), temp(0) == 90}, t, <|"ParameterValues" -> {k -> 0.1}|>)
SystemModel(Cooling)

>> m["ModelicaString"]
model Cooling
  parameter Real k = 0.1;
  Real temp(start = 90, fixed = true);
equation
  der(temp) = k*(20 - temp);
end Cooling;
```

An event resets a state:

```
>> CreateSystemModel("Drop", {v'(t) == -9.81, h'(t) == v(t), h(0) == 5, v(0) == 0, WhenEvent(h(t) <= 0, v(t) -> -0.7*v(t))}, t)
SystemModel(Drop)
```

### Related terms 
[ConnectSystemModelComponents](ConnectSystemModelComponents.md), [CreateDataSystemModel](CreateDataSystemModel.md), [SystemModel](SystemModel.md), [SetSystemModel](SetSystemModel.md), [Export](Export.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of CreateSystemModel](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/SystemModelFunctions.java#L132)
