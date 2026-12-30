## LaplaceTransform

```
LaplaceTransform(f,t,s)
```

> returns the laplace transform.

```
LaplaceTransform(f,t,s, Assumptions->assumptions)
```

> returns the laplace transform under the `assumptions` for the parameters of `f`.
 
See:
* [Wikipedia - Laplace transform](https://en.wikipedia.org/wiki/Laplace_transform)

### Examples

```
>> LaplaceTransform(t^2*Exp(2+3*t), t, s)
(2*E^2)/(-3+s)^3

>> LaplaceTransform(HeavisideTheta(t-a)/Sqrt(t^2-a^2), t, s, Assumptions->a>0)
BesselK(0,a*s)
```

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of LaplaceTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/LaplaceTransform.java#L53)

* [Rule definitions of LaplaceTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/rules/LaplaceTransformRules.m)
