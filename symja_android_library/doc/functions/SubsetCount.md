## SubsetCount

```
SubsetCount(list, sub)
```

> gives the number of subsets of `list` which match `sub` in any order, as `SubsetCases` finds them. The subsets have no position in common.

### Examples

```
>> SubsetCount({a, b, a, b, a}, {a, b})
2

>> SubsetCount({1, 2, 3, 4, 5, 6}, {x_, y_} /; x + y == 7)
3
```

### Related terms 
[SubsetCases](SubsetCases.md), `SubsetPosition`, [Count](Count.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SubsetCount](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ArrayFilterFunctions.java#L697)
