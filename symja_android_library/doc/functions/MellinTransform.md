## MellinTransform

```
MellinTransform(f, x, s)
```

> gives the Mellin transform `Integrate(x^(s-1) f, {x, 0, Infinity})`.

The transform uses sums, constant factors, powers of `x` and a table (`E^(-c x^p)`, `(c0 + c1 x^p)^-v`, `Sin(a x)`, `Cos(a x)`); other functions are integrated.

### Examples

```
>> MellinTransform(Exp(-3*x), x, s)
Gamma(s)/3^s

>> MellinTransform(1/(1 + x), x, s)
Pi*Csc(Pi*s)

>> MellinTransform(Sin(x), x, s)
Gamma(s)*Sin(1/2*Pi*s)
```

### Related terms 
[InverseMellinTransform](InverseMellinTransform.md), [LaplaceTransform](LaplaceTransform.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of MellinTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegralTransformFunctions.java#L789)
