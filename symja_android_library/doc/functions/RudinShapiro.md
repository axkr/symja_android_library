## RudinShapiro

```
RudinShapiro(n)
```

> gives the `n`-th term of the Rudin-Shapiro sequence, `(-1)^k` where `k` is the number of (possibly overlapping) blocks `11` in the binary digits of the non-negative integer `n`.

See:
* [Wikipedia - Rudin-Shapiro sequence](https://en.wikipedia.org/wiki/Rudin%E2%80%93Shapiro_sequence)
* [OEIS - A020985](https://oeis.org/A020985)

### Examples

```
>> Table(RudinShapiro(n), {n, 0, 15})
{1,1,1,-1,1,1,-1,1,1,1,1,-1,-1,-1,1,-1}
```

### Related terms
[ThueMorse](ThueMorse.md), [IntegerDigits](IntegerDigits.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of RudinShapiro](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegerSequenceFunctions.java#L110)
