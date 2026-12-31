## CarmichaelLambda

```
CarmichaelLambda(n)
```

>  the Carmichael function of `n`
 
See:  
* [Wikipedia - Carmichael function](https://en.wikipedia.org/wiki/Carmichael_function)

## Examples

```
>> CarmichaelLambda(35)
12
```

The values of the Carmichael function for `n = 1, 2, 3, ...`: [OEIS - A002322](https://oeis.org/A002322)

```
>> CarmichaelLambda(Range(24))
{1,1,2,2,4,2,6,2,6,4,10,2,12,6,4,4,16,6,18,4,6,10,22,2}
```

The Carmichael numbers are the composite numbers `n` for which `n - 1` is a multiple of the function value: [OEIS - A002997](https://oeis.org/A002997)

```
>> Select(Range(3, 9001, 2), CompositeQ(#) && Mod(# - 1, CarmichaelLambda(#)) == 0 &)
{561,1105,1729,2465,2821,6601,8911}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of CarmichaelLambda](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L820) 
