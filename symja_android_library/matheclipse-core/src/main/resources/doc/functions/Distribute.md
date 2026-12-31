## Distribute  

```
Distribute(f(x1, x2, x3,...))
```

> distributes one operator over another: a sum in an argument of `f` becomes a sum of calls of `f`. For example `f(a+b, c)` gives `f(a, c)+f(b, c)`.
 
See:  
* [Wikipedia - Distributive property](http://en.wikipedia.org/wiki/Distributive_property)
 
### Examples

```
>> Distribute((a+b)*(x+y+z))
a*x+a*y+a*z+b*x+b*y+B*z
```






### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Distribute](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/Algebra.java#L1768) 
