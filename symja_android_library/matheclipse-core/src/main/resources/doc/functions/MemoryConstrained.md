## MemoryConstrained

```
MemoryConstrained(expr, b)
```

> evaluates `expr`; if the Java heap runs out it returns `$Aborted`.

```
MemoryConstrained(expr, b, failexpr)
```

> returns `failexpr` if the memory runs out.

Symja does not count the memory an evaluation uses, so the bound `b` is not checked.

### Examples

```
>> MemoryConstrained(Factor(x^4 - 1), 10^6, failed)
(-1+x)*(1+x)*(1+x^2)
```

### Related terms 
[TimeConstrained](TimeConstrained.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of MemoryConstrained](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EvaluationControlFunctions.java#L252)
