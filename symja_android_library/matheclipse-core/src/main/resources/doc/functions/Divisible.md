## Divisible

```
Divisible(n, m)
```

> returns `True` if `n` could be divide by `m`. 

See:  
* [Wikipedia - Divisor](https://en.wikipedia.org/wiki/Divisor)


### Examples  

```
>> Divisible(42,7)
True
```

The numbers which are divisible by the sum of their decimal digits: [OEIS - A005349](https://oeis.org/A005349)

```
>> Select(Range(100), Divisible(#, Total(IntegerDigits(#))) &)
{1,2,3,4,5,6,7,8,9,10,12,18,20,21,24,27,30,36,40,42,45,48,50,54,60,63,70,72,80,
81,84,90,100}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Divisible](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L2344) 
