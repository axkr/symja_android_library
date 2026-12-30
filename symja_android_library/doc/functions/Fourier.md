## Fourier

```
Fourier(vector-of-complex-numbers)
```

> Discrete Fourier transform of a `vector-of-complex-numbers` of any length, or of a rectangular array of numbers along every dimension.  

```
Fourier(list, FourierParameters -> {a, b})
```

> uses `n^(-(1-a)/2) * Sum(list[[r]] * Exp(2*Pi*I*b*(r-1)*(s-1)/n), {r, 1, n})` for the `s`-th element; the default is `{0, 1}`.

The transform takes `O(n log n)` operations for every length `n`: a power of two uses a radix 2 transform, every other length (also a prime length) and every `b` other than `1` and `-1` uses Bluestein's chirp transform. Lists of fewer than 32 elements use the direct sum.

See
* [Wikipedia - Discrete Fourier transform](https://en.wikipedia.org/wiki/Discrete_Fourier_transform)

### Examples 

```
>> Fourier({1 + 2*I, 3 + 11*I})
{2.82843+I*9.19239,-1.41421+I*(-6.36396)}

>> Fourier({1,2,0,0})
{1.5,0.5+I*1.0,-0.5,0.5+I*(-1.0)}
```

A length which isn't a power of two:

```
>> Fourier({1,2,0,0,7})
{4.47214,1.69098+I*(-2.12663),-2.80902+I*(-1.31433),-2.80902+I*1.31433,1.69098+I*2.12663}
```
				
### Related terms

[InverseFourier](InverseFourier.md) 

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Fourier](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/Fourier.java#L17)
