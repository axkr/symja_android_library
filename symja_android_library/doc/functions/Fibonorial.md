## Fibonorial

```
Fibonorial(n)
```

> gives the product `Fibonacci(1) Fibonacci(2) ... Fibonacci(n)`.

### Examples

```
>> Fibonorial(7)
3120

>> Fibonorial(0)
1
```

The products of the first `n` Fibonacci numbers for `n = 0, 1, 2, ...`: [OEIS - A003266](https://oeis.org/A003266)

```
>> Table(Fibonorial(n), {n, 0, 10})
{1,1,1,2,6,30,240,3120,65520,2227680,122522400}
```

### Related terms 
[Fibonacci](Fibonacci.md), [Factorial](Factorial.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Fibonorial](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberSequenceFunctions.java#L130)
