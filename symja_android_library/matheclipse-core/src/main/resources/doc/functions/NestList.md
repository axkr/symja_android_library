## NestList

```
NestList(f, expr, n)
```
> starting with `expr`, iteratively applies `f` `n` times and returns a list of all intermediate results.

### Examples
 
``` 
>> NestList(f, x, 3)
{x,f(x),f(f(x)),f(f(f(x)))}
 
>> NestList(2 # &, 1, 8)
{1,2,4,8,16,32,64,128,256} 
```

Sylvester's sequence: every number is by `1` greater than the product of the numbers before it: [OEIS - A000058](https://oeis.org/A000058)

```
>> NestList(#^2 - # + 1 &, 2, 6)
{2,3,7,43,1807,3263443,10650056950807}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of NestList](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/Programming.java#L2178) 
