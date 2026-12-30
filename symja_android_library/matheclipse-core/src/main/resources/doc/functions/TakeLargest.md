## TakeLargest

```
TakeLargest({e_1, e_2, ..., e_i}, n) 
```

> returns the `n` largest real values from the list `{e_1, e_2, ..., e_i}`. Values which aren't all real are ordered by `NumericalOrder`.

```
TakeLargest({e_1, e_2, ..., e_i}, n, p)
```

> orders the values with the ordering function `p`.

```
TakeLargest({e_1, e_2, ..., e_i}, UpTo(n))
```

> returns all the values if there are fewer than `n`.

### Examples

```
>> TakeLargest(Prime(Range(10)), 3) 
{29,23,19}

>> TakeLargest({4,-9,6,1}, UpTo(7))
{6,4,1,-9}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TakeLargest](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ListFunctions.java#L10623)
