## CantorStaircase

```
CantorStaircase(x)
```

> gives the Cantor function: the base 3 digits of `x` up to the first `1`, with each `2` read as a binary `1`. It is `0` for `x <= 0` and `1` for `x >= 1`.

### Examples

```
>> CantorStaircase(1/4)
1/3

>> CantorStaircase(1/7)
1/4

>> CantorStaircase(0.25)
0.333333
```

### Related terms 
[MinkowskiQuestionMark](MinkowskiQuestionMark.md), `RealDigits`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of CantorStaircase](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/FractalNumberFunctions.java#L51)
