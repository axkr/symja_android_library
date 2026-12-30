## BlockRandom

```
BlockRandom(expr)
```

> evaluates `expr` with a copy of the random generator, so the random numbers drawn after `BlockRandom` are the same as without it.

### Examples

```
>> SeedRandom(42); a1 = RandomInteger(1000); SeedRandom(42); {BlockRandom(RandomInteger(1000)), RandomInteger(1000)} == {a1, a1}
True
```

### Related terms 
`SeedRandom`, [RandomInteger](RandomInteger.md), [RandomReal](RandomReal.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of BlockRandom](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EvaluationControlFunctions.java#L218)
