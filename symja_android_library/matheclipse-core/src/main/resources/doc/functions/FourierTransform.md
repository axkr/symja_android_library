## FourierTransform

```
FourierTransform(f, t, w)
```

> gives the Fourier transform `1/Sqrt(2 Pi) Integrate(f E^(I w t), {t, -Infinity, Infinity})`.

```
FourierTransform(f, t, w, FourierParameters -> {a, b})
```

> gives `Sqrt(Abs(b)/(2 Pi)^(1-a)) Integrate(f E^(I b w t), {t, -Infinity, Infinity})`.

The transform uses sums, constant factors, powers of `t`, factors `E^(c t)` and a table of standard pairs (Gaussians, `E^(-a Abs(t))`, `HeavisideTheta(t) E^(-a t)`, `1/(a + b t^2)`, `DiracDelta`, `HeavisideTheta`, `Sign`, `Sin(a t)/t`, trigonometric functions); other functions are integrated.

### Examples

```
>> FourierTransform(Exp(-t^2), t, w)
1/(Sqrt(2)*E^(w^2/4))

>> FourierTransform(HeavisideTheta(t)*Exp(-5*t), t, w)
1/(Sqrt(2*Pi)*(5-I*w))

>> FourierTransform(Exp(-t^2), t, w, FourierParameters -> {1, -1})
Sqrt(Pi)/E^(w^2/4)
```

### Related terms 
[InverseFourierTransform](InverseFourierTransform.md), `FourierCosTransform`, `FourierSinTransform`, [InverseFourierCosTransform](InverseFourierCosTransform.md), [InverseFourierSinTransform](InverseFourierSinTransform.md), [LaplaceTransform](LaplaceTransform.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of FourierTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegralTransformFunctions.java#L91)
