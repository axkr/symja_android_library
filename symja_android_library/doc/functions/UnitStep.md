## UnitStep

```
UnitStep(expr)
```

> is the unit step function: `0` for a negative number and `1` for every other real number.

```
UnitStep(x1, x2, ...)
```

> is `0` if at least one of the numbers `xi` is negative, and `1` otherwise.
  
See
* [Wikipedia - Heaviside step function](https://en.wikipedia.org/wiki/Heaviside_step_function)  
* [Wikipedia - Step function](https://en.wikipedia.org/wiki/Step_function)

### Examples

```
>> UnitStep(-42)
0
```

### Related terms 
[Piecewise](Piecewise.md)


### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of UnitStep](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/PiecewiseFunctions.java#L1049) 
