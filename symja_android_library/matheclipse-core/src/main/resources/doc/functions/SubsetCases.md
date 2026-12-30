## SubsetCases

```
SubsetCases(list, sublist -> rhs)
```

or

```
SubsetCases(list, sublist :> rhs)
```

> returns a list of the right-hand-side `rhs` for the matching sublist pattern expression `sublist` in `list`.
 
```
SubsetCases(list, sublist)
```

> returns a list of the matching sublist pattern expressions `sublist` in `list`.

```
SubsetCases(list, sublist, Overlaps -> True)
```

> also returns the matching sublists which share elements. The default `False` uses every element of `list` at most once, `All` gives every matching selection of elements.

**Note:** this function doesn't support pattern sequences at the moment.

### Examples

```
>> SubsetCases({a,b,c,d},{x_,y_} :> f(x,y))
{f(a,b),f(c,d)}
        
>> SubsetCases({a,b,c,d},{x_,y_}) 
{{a,b},{c,d}}

>> SubsetCases({1,2,3,4,5}, {x_,y_} /; x+y==5, Overlaps -> True)
{{1,4},{2,3}}
```

A condition on the pattern is tested on every combination of the elements:

```
>> SubsetCases({1, 2, 3, 4, 5, 6}, {x_, y_} /; x + y == 7)
{{1,6},{2,5},{3,4}}
```

### Related terms
[SubsetReplace](SubsetReplace.md), [SubsetQ](SubsetQ.md)

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of SubsetCases](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/SubsetFunctions.java#L80)
