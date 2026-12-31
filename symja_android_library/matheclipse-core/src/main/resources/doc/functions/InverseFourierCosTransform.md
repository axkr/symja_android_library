## InverseFourierCosTransform

```
InverseFourierCosTransform(g, w, t)
```

> gives the inverse Fourier cosine transform; with the default parameters it is the Fourier cosine transform itself.

### Examples

```
>> InverseFourierCosTransform(Sqrt(2/Pi)/(1 + w^2), w, t)
E^(-t)
```

### Related terms 
[FourierTransform](FourierTransform.md), [InverseFourierTransform](InverseFourierTransform.md), `FourierCosTransform`, `FourierSinTransform`, [InverseFourierSinTransform](InverseFourierSinTransform.md), [LaplaceTransform](LaplaceTransform.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of InverseFourierCosTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegralTransformFunctions.java#L740)
