## DeleteCases

```
DeleteCases(list, pattern)
```
> returns the elements of `list` that do not match `pattern`.

```
DeleteCases(list, pattern, levelspec, n)
```
> deletes at most `n` matches at the levels of `levelspec`. With `n = 0` nothing is deleted.

### Examples
```
>> DeleteCases({a, 1, 2.5, "string"}, _Integer|_Real)
{a,"string"}
 
>> DeleteCases({a, b, 1, c, 2, 3}, _Symbol)
{1,2,3}

>> DeleteCases({7, 8, 7}, 7, {1}, 1)
{8,7}
```

The numbers which are not prime: [OEIS - A018252](https://oeis.org/A018252)

```
>> DeleteCases(Range(24), _?PrimeQ)
{1,4,6,8,9,10,12,14,15,16,18,20,21,22,24}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of DeleteCases](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ListFunctions.java#L3251)
