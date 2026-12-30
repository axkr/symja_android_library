## InverseMellinTransform

```
InverseMellinTransform(g, s, x)
```

> gives the function whose Mellin transform is `g`.

It reverses the table of `MellinTransform`: `Gamma(s/p + a)`, `c^-s` factors, `Gamma(s) Gamma(a - s)`, `Pi Csc(Pi s)`, `Gamma(s) Sin(Pi s/2)` and `Gamma(s) Cos(Pi s/2)`.

### Examples

```
>> InverseMellinTransform(Gamma(s)/2^s, s, x)
E^(-2*x)

>> InverseMellinTransform(Pi*Csc(Pi*s), s, x)
1/(1+x)
```

### Related terms 
[MellinTransform](MellinTransform.md), [LaplaceTransform](LaplaceTransform.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of InverseMellinTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegralTransformFunctions.java#L914)
