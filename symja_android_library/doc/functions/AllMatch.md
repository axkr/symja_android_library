## AllMatch

```
AllMatch(expr, form)
```

> gives `True` if all elements of `expr` match `form`.

```
AllMatch(expr, form, levelspec)
```

> tests the parts of `expr` at `levelspec`.

```
AllMatch(form)[expr]
```

> is the operator form of `AllMatch`.

### Examples

```
>> AllMatch({2, 4, 6}, _?EvenQ)
True

>> AllMatch({{1, 2}, {3, x}}, _Integer, {2})
False
```

The numbers which have only even digits (OEIS starts with `0`): [OEIS - A014263](https://oeis.org/A014263)

```
>> Select(Range(90), AllMatch(IntegerDigits(#), _?EvenQ) &)
{2,4,6,8,20,22,24,26,28,40,42,44,46,48,60,62,64,66,68,80,82,84,86,88}
```

### Related terms 
[AnyMatch](AnyMatch.md), [MatchQ](MatchQ.md), [AllTrue](AllTrue.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of AllMatch](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ListOperatorFunctions.java#L135)
