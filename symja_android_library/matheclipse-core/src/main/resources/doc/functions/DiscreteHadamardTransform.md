## DiscreteHadamardTransform

```
DiscreteHadamardTransform(data)
```

> returns the Walsh-Hadamard transform of `data` in sequency order, scaled by `1/Sqrt(n)`.

The data are padded with zeros to a length `n` which is a power of 2. A matrix is transformed along both dimensions. Exact data give exact results. The option `Method -> "BitComplement"` gives the coefficients in the natural instead of the sequency order.

See
* [Wikipedia - Hadamard transform](https://en.wikipedia.org/wiki/Hadamard_transform)

### Examples

```
>> DiscreteHadamardTransform({5, 1, 2, 2})
{5,1,2,2}

>> DiscreteHadamardTransform({1, 0, 0, 0})
{1/2,1/2,1/2,1/2}
```

### Related terms

[Fourier](Fourier.md), `HadamardMatrix`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of DiscreteHadamardTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/SignalFunctions.java#L144)
