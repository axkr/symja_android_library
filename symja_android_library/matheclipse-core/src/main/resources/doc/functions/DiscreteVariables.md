## DiscreteVariables

```
NDSolve(eqns, funcs, {t, tmin, tmax}, DiscreteVariables -> {d1, d2, ...})
```

> is an option of `NDSolve` and `NDSolveValue`, which names functions `d` (or `d(t)`) that keep their value between the actions of the `WhenEvent` entries of the equations.

Each discrete variable is integrated with `d'(t) == 0`, so it needs an initial value `d(t0) == v` and changes only where an event sets it, like `WhenEvent(cond, d(t) -> value)`. A discrete variable which isn't among `funcs` is left out of the result. At the time of an event the solution has the value after the action, also at the end of the range. A discrete variable without an initial value prints `NDSolve::ndnco`, a built-in symbol `NDSolve::ivar`. The default is `DiscreteVariables -> {}`.

`DiscreteVariables` has no evaluation of its own.

### Examples

The slope `a` changes its sign at every whole `t`:

```
>> s = NDSolve({x'(t) == a(t), x(0) == 0, a(0) == 1, WhenEvent(Mod(t, 1) == 0, a(t) -> -a(t))}, {x, a}, {t, 0, 3}, DiscreteVariables -> {a}); {x(0.5), x(1.5), x(2.5), a(0.5), a(1.5)} /. s
{{0.5,0.5,0.5,1.0,-1.0}}
```

`x` stops growing where it reaches `3/4`:

```
>> s = NDSolve({x'(t) == a(t), x(0) == 0, a(0) == 1, WhenEvent(x(t) == 3/4, a(t) -> 0)}, x, {t, 0, 3}, DiscreteVariables -> a); {x(1/2), x(2)} /. s
{{0.5,0.75}}
```

### Related terms
[NDSolve](NDSolve.md)

### Github

* [Implementation of DiscreteVariables](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/NDSolve.java)
