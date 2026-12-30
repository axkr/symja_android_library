## ParametricFunction

```
ParametricFunction(...)
```

> is the function of parameters which `ParametricNDSolveValue` gives.

```
pf(v1, v2, ...)
```

> solves the differential equations for the parameter values `vi`.

The solution for given parameter values is stored, so the same values don't solve the equations again.

### Examples

```
>> pf = ParametricNDSolveValue({y'(t) == -a*y(t), y(0) == 1}, y(2), {t, 0, 2}, {a})
ParametricFunction(<>)

>> Head(pf)
ParametricFunction

>> pf(0.5)
0.367879
```

### Related terms
[ParametricNDSolveValue](ParametricNDSolveValue.md), [InterpolatingFunction](InterpolatingFunction.md)
