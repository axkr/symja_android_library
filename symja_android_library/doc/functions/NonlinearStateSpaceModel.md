## NonlinearStateSpaceModel

```
NonlinearStateSpaceModel({f, g}, {x1, x2, ...}, {u1, u2, ...})
```

> represents the system `x' = f(x, u)`, `y = g(x, u)` with the states `x`, the inputs `u` and the outputs `y`.

```
NonlinearStateSpaceModel({f, g}, {{x1, x10}, ...}, {{u1, u10}, ...})
```

> gives the operating values of the variables. A value which is not given is `0`.

```
NonlinearStateSpaceModel(model)
```

> converts a `StateSpaceModel`, `AffineStateSpaceModel` or `TransferFunctionModel`.

```
NonlinearStateSpaceModel(equations, states, inputs, outputs, t)
```

> gives the model of differential equations. The states of a function are its derivatives below the highest one; they keep the given order, and missing ones are added. A name `x` of a function stands for `x(t)`.

`StateSpaceModel(model)` is the linear approximation at the operating values. A function with a corner, such as `Abs` or `Max`, has the derivative of its branch there. `OutputResponse(model, u, {t, tmin, tmax})` solves the equations numerically; the states start at their operating values, or at `x0` for `OutputResponse({model, x0}, u, {t, tmin, tmax})`. With the option `SamplingPeriod -> T` the system is `x(k+1) = f(x(k), u(k))`.

`CreateSystemModel`, `ConnectSystemModelController` and the other functions for system models accept a continuous-time model. The operating values are the start values of the states and inputs.

### Examples

```
>> model = NonlinearStateSpaceModel({{w, -Sin(a) - w + u}, {a}}, {{a, 1}, w}, {u})
NonlinearStateSpaceModel({{w,u-w-Sin(a)},{a}},{{a,1},w},{u})

>> OutputResponse(model, 0, {t, 0, 5}) /. t->5.0
{-0.0846353}
```

The linear approximation at the upper position of a pendulum:

```
>> StateSpaceModel(NonlinearStateSpaceModel({{w, -Sin(a) - w + u}, {a}}, {{a, Pi}, w}, {u}))
StateSpaceModel({{{0,1},{1,-1}},{{0},{1}},{{1,0}},{{0}}})

>> NonlinearStateSpaceModel({z''(t) + z(t)^3 == f(t)}, {z(t)}, {f(t)}, {z(t)}, t)
NonlinearStateSpaceModel({{z'(t),f(t)-z(t)^3},{z(t)}},{z(t),z'(t)},{f(t)})
```

### Related terms 
[AffineStateSpaceModel](AffineStateSpaceModel.md), [StateSpaceModel](StateSpaceModel.md), `OutputResponse`, [CreateSystemModel](CreateSystemModel.md), [PIDTune](PIDTune.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of NonlinearStateSpaceModel](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NonlinearStateSpace.java#L1122)
