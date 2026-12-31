## ParametricNDSolve

```
ParametricNDSolve(eqns, u, {x, xmin, xmax}, pars)
```

> gives the rules `{u -> ParametricFunction(...)}` with the solutions of the differential equations for numerical values of the parameters `pars`.

### Examples

```
>> Head(y /. First(ParametricNDSolve({y'(x) == a*y(x), y(0) == 1}, y, {x, 0, 1}, {a})))
ParametricFunction
```

### Related terms 
[ParametricNDSolveValue](ParametricNDSolveValue.md), [NDSolve](NDSolve.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ParametricNDSolve](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/AsymptoticComparisonFunctions.java#L497)
