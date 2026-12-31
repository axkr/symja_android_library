## Accumulate

```
Accumulate(list)
```

> accumulate the values of `list` returning a new list.

### Examples

```
>> Accumulate({1, 2, 3})
{1,3,6}
```

The sums of the first `n` primes: [OEIS - A007504](https://oeis.org/A007504)

```
>> Accumulate(Prime(Range(20)))
{2,5,10,17,28,41,58,77,100,129,160,197,238,281,328,381,440,501,568,639}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Accumulate](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ListFunctions.java#L747) 
