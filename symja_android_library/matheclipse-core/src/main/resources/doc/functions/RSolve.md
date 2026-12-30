## RSolve

```
RSolve(equation, y(var), var)
```
> attempts to solve a recurrence `equation` for the function `y(var)` and variable `var`.

See:  
* [Wikipedia - Recurrence relation](https://en.wikipedia.org/wiki/Recurrence_relation)
* [Wikipedia - Z-transform](https://en.wikipedia.org/wiki/Z-transform)

### Examples

```
>> RSolve({a(n+5)==a(n+1)+a(n),a(0)==5,a(1)==0,a(2)==0,a(3)==0,a(4)==4}, a(n), n)
{{a(n)->Root(-1-#1+#1^5&,1,0)^n+Root(-1-#1+#1^5&,2,0)^n+Root(-1-#1+#1^5&,3,0)^n+Root(-1-#1+#1^5&,4,0)^n+Root(-1-#1+#1^5&,5,0)^n}}
```

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of RSolve](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/RSolve.java#L36)
