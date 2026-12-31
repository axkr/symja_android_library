## UnateQ

```
UnateQ(bf)
```

> gives `True` if the Boolean function `bf` is positive unate, i.e. monotone increasing, in all its variables, and `False` otherwise.

```
UnateQ(bf, {x1, x2, ...})
```

> tests only the variables `x1, x2, ...`.

The test runs over the truth table of `bf`.

### Examples

```
>> UnateQ(p || (q && r))
True

>> UnateQ(Xor(p, q))
False

>> UnateQ(!p && q)
False

>> UnateQ(!p && q, {q})
True
```

The number of Boolean functions of `n = 1, 2, 3` variables which are monotone increasing, the Dedekind numbers: [OEIS - A000372](https://oeis.org/A000372)

```
>> Table(Count(Range(0, 2^2^n - 1), k_ /; UnateQ(BooleanFunction(k, Take({x, y, z}, n)))), {n, 1, 3})
{3,6,20}
```

### Related terms 
[BooleanVariables](BooleanVariables.md), [BooleanTable](BooleanTable.md), [BooleanMinimize](BooleanMinimize.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of UnateQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/AlgebraLogicFunctions.java#L603)
