## InverseFourierTransform

```
InverseFourierTransform(g, w, t)
```

> gives the inverse Fourier transform `1/Sqrt(2 Pi) Integrate(g E^(-I w t), {w, -Infinity, Infinity})`.

```
InverseFourierTransform(g, w, t, FourierParameters -> {a, b})
```

> is the Fourier transform with the parameters `{-a, -b}`.

### Examples

```
>> InverseFourierTransform(Exp(-w^2/4)/Sqrt(2), w, t)
E^(-t^2)

>> InverseFourierTransform(2/(1 + w^2), w, t, FourierParameters -> {1, 1})
E^(-Abs(t))
```

### Related terms 
[FourierTransform](FourierTransform.md), `FourierCosTransform`, `FourierSinTransform`, [InverseFourierCosTransform](InverseFourierCosTransform.md), [InverseFourierSinTransform](InverseFourierSinTransform.md), [LaplaceTransform](LaplaceTransform.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of InverseFourierTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegralTransformFunctions.java#L91)
