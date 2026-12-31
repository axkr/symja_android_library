## GoldbachList

```
GoldbachList(even-number)
```

> return the list of Goldbach prime pairs for the `even-number`

```
GoldbachList(even-number, max-results)
```

> return `max-results` number of pairs. 

See
* [Wikipedia - Goldbach's_conjecture](https://en.wikipedia.org/wiki/Goldbach%27s_conjecture) 
 
### Examples

``` 
>> GoldbachList(64)
{{3,61},{5,59},{11,53},{17,47},{23,41}} 

>> GoldbachList(1000000000000000000,1)
{{11,999999999999999989}}
```

The number of ways to write the even numbers from `6` as a sum of two primes: [OEIS - A045917](https://oeis.org/A045917)

```
>> Table(Length(GoldbachList(2*n)), {n, 3, 24})
{1,1,2,1,2,2,2,2,3,3,3,2,3,2,4,4,2,3,4,3,4,5}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of GoldbachList](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L4720) 
