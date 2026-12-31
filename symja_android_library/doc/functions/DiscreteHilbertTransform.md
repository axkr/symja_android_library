## DiscreteHilbertTransform

```
DiscreteHilbertTransform(data)
```

> returns the periodic discrete Hilbert transform of real data.

The discrete Fourier transform is multiplied by `-I` at the positive and by `I` at the negative frequencies. A matrix is transformed along both dimensions.

See
* [Wikipedia - Hilbert transform](https://en.wikipedia.org/wiki/Hilbert_transform)

### Examples

```
>> DiscreteHilbertTransform({1, 0, 0, 0})
{0,0.5,0,-0.5}

>> DiscreteHilbertTransform({1, 2, 3, 4})
{1.0,-1.0,-1.0,1.0}
```

### Related terms

[Fourier](Fourier.md), [HilbertMatrix](HilbertMatrix.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of DiscreteHilbertTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/SignalFunctions.java#L252)
