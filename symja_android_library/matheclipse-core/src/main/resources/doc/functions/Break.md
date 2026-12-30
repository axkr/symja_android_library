## Break

``` 
Break()
``` 
> exits a `For`, `While`, or `Do` loop, which returns `Null`.

``` 
Break(value)
``` 
> exits the innermost loop, which returns `value`.

``` 
Break(value, head)
``` 
> exits the innermost loop with head `head` (`For`, `While` or `Do`), which returns `value`. Without such a loop around it, the `Break` isn't taken by another loop.

All iterators of one `Do` are one loop: `Break` and `Return` leave all of them.

### Examples
``` 
>> n = 0
0

>> While(True, If(n>10, Break()); n=n+1)
>> n
11

>> m = 1; While(True, m = 3*m; If(m > 50, Break(m - 1)))
80

>> Do(While(True, Break(q, Do)); Print(unreached), {5})
q
```

### Related terms 
[Continue](Continue.md), [Do](Do.md), [For](For.md), [While](While.md) 

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Break](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/Programming.java#L254)
