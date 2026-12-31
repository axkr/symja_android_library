## MangoldtLambda

```
MangoldtLambda(n)
```

>  the von Mangoldt function of `n`

See:
* [Wikipedia - Von Mangoldt function](https://en.wikipedia.org/wiki/Von_Mangoldt_function)

## Examples

```
>> MangoldtLambda({1,2,3,4,5,6,7,8,9})
{0,Log(2),Log(3),Log(2),Log(5),0,Log(7),Log(2),Log(3)}
```

The exponential of the Mangoldt function is the prime `p` for a power of `p`, otherwise `1`: [OEIS - A014963](https://oeis.org/A014963)

```
>> Table(Exp(MangoldtLambda(n)), {n, 1, 20})
{1,2,3,2,5,1,7,2,3,1,11,1,13,1,1,2,17,1,19,1}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of MangoldtLambda](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L5593) 
