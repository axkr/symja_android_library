## Divisors

```
Divisors(n)
```

> returns all integers that divide the integer `n`. 

See:  
* [Wikipedia - Divisor](https://en.wikipedia.org/wiki/Divisor)

### Examples  

```
>> Divisors(990)
{1,2,3,5,6,9,10,11,15,18,22,30,33,45,55,66,90,99,110,165,198,330,495,990}

>> Divisors(341550071728321)
{1,10670053,32010157,341550071728321} 

>> Divisors(2010)
{1,2,3,5,6,10,15,30,67,134,201,335,402,670,1005,2010}
```

The divisors of `1`, `2`, `3`, ... one after the other: [OEIS - A027750](https://oeis.org/A027750)

```
>> Flatten(Map(Divisors, Range(14)))
{1,1,2,1,3,1,2,4,1,5,1,2,3,6,1,7,1,2,4,8,1,3,9,1,2,5,10,1,11,1,2,3,4,6,12,1,13,1,
2,7,14}
```

The numbers `n` for which `n` and `n + 1` have the same number of divisors: [OEIS - A005237](https://oeis.org/A005237)

```
>> Select(Range(140), Length(Divisors(#)) == Length(Divisors(# + 1)) &)
{2,14,21,26,33,34,38,44,57,75,85,86,93,94,98,104,116,118,122,133,135}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Divisors](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/Divisors.java#L45) 
