## ImplicitD

```
ImplicitD(f == g, y, x)
```

> gives the derivative of `y` with respect to `x`, where `y` depends on `x` through the equation `f == g`.

```
ImplicitD(f == g, y, {x, n})
```

> gives the `n`-th derivative for a positive integer `n`.

```
ImplicitD({f1 == g1, f2 == g2, ...}, {y1, y2, ...}, x)
```

> gives the list of the derivatives of `y1, y2, ...`, which depend on `x` through the system of equations. There must be as many equations as dependent variables.

If the derivative of the equation with respect to `y` is zero, `ImplicitD` prints a message and stays unevaluated.

See:
* [Wikipedia - Implicit function](https://en.wikipedia.org/wiki/Implicit_function)
* [Wikipedia - Implicit function theorem](https://en.wikipedia.org/wiki/Implicit_function_theorem)

### Examples

```
>> ImplicitD(x*y^3+x^2==5, y, x)
(-2*x-y^3)/(3*x*y^2)
```

The second derivative on a circle:

```
>> ImplicitD(x^2+y^2==4, y, {x, 2})
(-x^2-y^2)/y^3
```

A system of two equations:

```
>> ImplicitD({x+y*z==1, x*z-y==2}, {y, z}, x)
{(-x+y*z)/(y+x*z),(-1-z^2)/(y+x*z)}
```

### Related terms
[D](D.md), [Dt](Dt.md), [Grad](Grad.md), [Solve](Solve.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ImplicitD](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/ImplicitD.java#L37)
