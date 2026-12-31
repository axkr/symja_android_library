## InverseFourierSinTransform

```
InverseFourierSinTransform(g, w, t)
```

> gives the inverse Fourier sine transform; with the default parameters it is the Fourier sine transform itself.

### Examples

```
>> InverseFourierSinTransform(Sqrt(2/Pi)*w/(1 + w^2), w, t)
E^(-t)
```

### Related terms 
[FourierTransform](FourierTransform.md), [InverseFourierTransform](InverseFourierTransform.md), `FourierCosTransform`, `FourierSinTransform`, [InverseFourierCosTransform](InverseFourierCosTransform.md), [LaplaceTransform](LaplaceTransform.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of InverseFourierSinTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegralTransformFunctions.java#L740)
