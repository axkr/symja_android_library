## AnyMatch

```
AnyMatch(expr, form)
```

> gives `True` if an element of `expr` matches `form`.

```
AnyMatch(expr, form, levelspec)
```

> tests the parts of `expr` at `levelspec`.

```
AnyMatch(form)[expr]
```

> is the operator form of `AnyMatch`.

### Examples

```
>> AnyMatch({a, "s", 3}, _String)
True

>> AnyMatch({}, _)
False
```

The numbers which have a digit `7`: [OEIS - A011537](https://oeis.org/A011537)

```
>> Select(Range(80), AnyMatch(IntegerDigits(#), 7) &)
{7,17,27,37,47,57,67,70,71,72,73,74,75,76,77,78,79}
```

### Related terms 
[AllMatch](AllMatch.md), [MatchQ](MatchQ.md), [AnyTrue](AnyTrue.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of AnyMatch](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ListOperatorFunctions.java#L135)
