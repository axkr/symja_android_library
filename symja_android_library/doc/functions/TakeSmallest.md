## TakeSmallest

```
TakeSmallest({e_1, e_2, ..., e_i}, n) 
```

> returns the `n` smallest real values from the list `{e_1, e_2, ..., e_i}`. Values which aren't all real are ordered by `NumericalOrder`.

```
TakeSmallest({e_1, e_2, ..., e_i}, n, p)
```

> orders the values with the ordering function `p`.

```
TakeSmallest({e_1, e_2, ..., e_i}, UpTo(n))
```

> returns all the values if there are fewer than `n`.

### Examples

```
>> TakeSmallest(Prime(Range(10)), 3) 
{2,3,5}

>> TakeSmallest({4,-9,6,1}, UpTo(7))
{-9,1,4,6}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TakeSmallest](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ListFunctions.java#L10623)
