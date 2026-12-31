## ThueMorse

```
ThueMorse(n)
```

> gives the `n`-th term of the Thue-Morse sequence, the parity of the number of ones in the binary digits of the integer `n` (`ThueMorse(-n) == ThueMorse(n)`).

See:
* [Wikipedia - Thue-Morse sequence](https://en.wikipedia.org/wiki/Thue%E2%80%93Morse_sequence)
* [OEIS - A010060](https://oeis.org/A010060)

### Examples

```
>> Table(ThueMorse(n), {n, 0, 15})
{0,1,1,0,1,0,0,1,1,0,0,1,0,1,1,0}
```

### Related terms
[RudinShapiro](RudinShapiro.md), [DigitCount](DigitCount.md), [IntegerDigits](IntegerDigits.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ThueMorse](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegerSequenceFunctions.java#L78)
