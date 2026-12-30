## TakeLargestBy

```
TakeLargestBy({e_1, e_2, ..., e_i}, function, n) 
```

> returns the `n` values from the list `{e_1, e_2, ..., e_i}`, where `function(e_i)` is largest.

```
TakeLargestBy({e_1, e_2, ..., e_i}, function, UpTo(n))
```

> returns all the values if there are fewer than `n`.

### Examples

```
>> TakeLargestBy(Prime(Range(10)),Mod(#,7)&, 3) 
{13,5,19}

>> TakeLargestBy({4,-9,6,1}, Abs, UpTo(7))
{-9,6,4,1}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TakeLargestBy](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ListFunctions.java#L10686)
