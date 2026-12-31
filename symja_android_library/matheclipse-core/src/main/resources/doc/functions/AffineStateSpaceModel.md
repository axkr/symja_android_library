## AffineStateSpaceModel

```
AffineStateSpaceModel({a, b, c, d}, {x1, x2, ...})
```

> represents the system `x' = a(x) + b(x).u`, `y = c(x) + d(x).u`. `a` and `c` are lists, `b` and `d` are matrices with a column for each input. `d` may be left out if it is zero, and `c` if the outputs are the states.

```
AffineStateSpaceModel({a, b, c, d}, {{x1, x10}, ...}, {{u1, u10}, ...})
```

> gives names for the inputs and the operating values of the variables. A value which is not given is `0`.

```
AffineStateSpaceModel(model)
```

> converts a `StateSpaceModel`, `NonlinearStateSpaceModel` or `TransferFunctionModel`. A model which is not affine in its inputs is approximated near their operating values.

```
AffineStateSpaceModel(equations, states, inputs, outputs, t)
```

> gives the model of differential equations.

`StateSpaceModel(model)` is the linear approximation at the operating values, and `OutputResponse` gives the response to an input, as for a [NonlinearStateSpaceModel](NonlinearStateSpaceModel.md).

### Examples

```
>> model = AffineStateSpaceModel({{-p^2}, {{1 + p}}, {p}}, {{p, 1}})
AffineStateSpaceModel({{-p^2},{{1+p}},{p}},{{p,1}})

>> StateSpaceModel(model)
StateSpaceModel({{{-2}},{{2}},{{1}},{{0}}})

>> AffineStateSpaceModel(NonlinearStateSpaceModel({{-p + u*Sin(p)}, {p}}, {p}, {u}))
AffineStateSpaceModel({{-p},{{Sin(p)}},{p},{{0}}},{p},{u})
```

### Related terms 
[NonlinearStateSpaceModel](NonlinearStateSpaceModel.md), [StateSpaceModel](StateSpaceModel.md), `OutputResponse`, [CreateSystemModel](CreateSystemModel.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of AffineStateSpaceModel](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NonlinearStateSpace.java#L1122)
