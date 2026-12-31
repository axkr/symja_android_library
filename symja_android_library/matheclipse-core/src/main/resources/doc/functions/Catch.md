## Catch

```
Catch(expr)
```

> catches a value thrown by `Throw`: if `Throw(value)` is evaluated inside `expr`, the result is `value`, otherwise it is the value of `expr`.

```
Catch(expr, form)
```

> catches only a `Throw(value, tag)` whose `tag` matches the pattern `form`. 

```
Catch(expr, form, f)
```

> returns `f(value, tag)`. 

### Examples

Exit to the enclosing `Catch` as soon as `Throw` is evaluated:

```
>> Catch(r; s; Throw(t); u; v)
t
```

Define a function that can "throw an exception":

```
>> f(x_) := If(x > 12, Throw(overflow), x!)
```

The result of `Catch` is just what is thrown by `Throw`:

```
>> Catch(f(1) + f(15))
overflow
     
>> Catch(f(1) + f(4))
25
```






### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Catch](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/Programming.java#L381) 
