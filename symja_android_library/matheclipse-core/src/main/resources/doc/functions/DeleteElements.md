## DeleteElements

```
DeleteElements(list, {e1, e2, ...})
```

> deletes every element of `list` which is the same (`SameQ`) as one of the `ei`.

```
DeleteElements(list, n -> {e1, e2, ...})
```

> deletes at most `n` occurrences of each `ei`, the first ones. `{n1, n2, ...} -> {e1, e2, ...}` gives each element its own count.

```
DeleteElements(elems)[list]
```

> is the operator form of `DeleteElements`.

### Examples

```
>> DeleteElements({3, 1, 3, 2, 1}, {1, 2, 9})
{3,3}

>> DeleteElements({3, 1, 3, 2, 1}, 1 -> {3, 1})
{3,2,1}

>> DeleteElements({2.0, 2}, {2})
{2.0}
```

The numbers which are not squares: [OEIS - A000037](https://oeis.org/A000037)

```
>> DeleteElements(Range(24), Range(4)^2)
{2,3,5,6,7,8,10,11,12,13,14,15,17,18,19,20,21,22,23,24}
```

### Related terms 
[DeleteCases](DeleteCases.md), [Complement](Complement.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of DeleteElements](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ListOperatorFunctions.java#L190)
