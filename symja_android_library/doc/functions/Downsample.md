## Downsample

```
Downsample(array, n)
```

> gives every `n`-th element along every axis of `array`, starting with the first one.

```
Downsample(array, n, offset)
```

> starts with the element at `offset`. `n` and `offset` may be lists with one entry per dimension.

### Examples

```
>> Downsample({p, q, r, s, t, u, v}, 3)
{p,s,v}

>> Downsample({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}}, {2, 2})
{{1,3},{7,9}}
```

Every second Fibonacci number: [OEIS - A001519](https://oeis.org/A001519)

```
>> Downsample(Fibonacci(Range(21)), 2)
{1,2,5,13,34,89,233,610,1597,4181,10946}
```

### Related terms 
[Take](Take.md), [Part](Part.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Downsample](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ListOperatorFunctions.java#L439)
