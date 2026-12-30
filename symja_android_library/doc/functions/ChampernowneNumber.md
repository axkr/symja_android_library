## ChampernowneNumber

```
ChampernowneNumber()
ChampernowneNumber(b)
```

> gives the Champernowne constant `0.123456789101112...` formed by concatenating the positive integers in base `b` (default `10`).

See:
* [Wikipedia - Champernowne constant](https://en.wikipedia.org/wiki/Champernowne_constant)
* [OEIS - A033307](https://oeis.org/A033307)

### Examples

```
>> N(ChampernowneNumber(), 40)
0.1234567891011121314151617181920212223243

>> N(ChampernowneNumber(2), 30)
0.862240125868054571557790283249
```

### Related terms
[N](N.md), `RealDigits`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ChampernowneNumber](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegerSequenceFunctions.java#L363)
