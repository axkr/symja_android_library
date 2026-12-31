## ParametricNDSolveValue

```
ParametricNDSolveValue(eqns, expr, {t, tmin, tmax}, {p1, p2, ...})
```

> gives a function of the parameters `pi`, which solves the differential equations `eqns` numerically and gives the value of `expr` for the solution.

The result is a `ParametricFunction`. The equations are solved when it is applied to numbers. The options are the ones of `NDSolveValue`.

### Examples

```
>> pf = ParametricNDSolveValue({y'(t) == -a*y(t), y(0) == 1}, y(2), {t, 0, 2}, {a})
ParametricFunction(<>)

>> pf(1)
0.135335

>> {pf(0.5), Exp(-1.0)}
{0.367879,0.367879}

>> ParametricNDSolveValue({y'(t) == a*y(t), y(0) == b}, y, {t, 0, 1}, {a, b})[1, 2]
InterpolatingFunction({{0.0,1.0}},<>)
```

### Related terms
`NDSolveValue`, [NDSolve](NDSolve.md), [ParametricFunction](ParametricFunction.md), [InterpolatingFunction](InterpolatingFunction.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ParametricNDSolveValue](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/ParametricNDSolveValue.java#L28)
