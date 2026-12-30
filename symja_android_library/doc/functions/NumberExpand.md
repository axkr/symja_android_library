## NumberExpand

```
NumberExpand(n)
NumberExpand(n, b)
NumberExpand(n, b, len)
```

> gives the list of the digits of the integer `n` in base `b` (default `10`) multiplied by their place values, starting at the leading digit; a length `len` beyond the units place appends the zero fractional terms. A machine real number in base `10` gives 15 exact terms and the remaining machine real.

### Examples

```
>> NumberExpand(90714)
{90000,0,700,10,4}

>> NumberExpand(90714, 7)
{84035,4802,1715,147,14,1}

>> NumberExpand(255, 16, 3)
{240,15,0}

>> NumberExpand(3.25)
{3,1/5,1/20,0,0,0,0,0,0,0,0,0,0,0,0,0.0}
```

### Related terms
[NumberCompose](NumberCompose.md), [IntegerDigits](IntegerDigits.md), `NumberDecompose`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of NumberExpand](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegerSequenceFunctions.java#L145)
