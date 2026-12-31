## ToExpression

```
ToExpression("string")
```

> interprets a given string as Symja input.

```
ToExpression("string", form)
```

> converts the `string` given in `form` into an expression.

```
ToExpression("string", form, head)
```

> applies the `head` to the expression before evaluating it.

### Examples

```
>> ToExpression("1+2")
3

>> ToExpression("{2, 3, 1}", InputForm, Max)
3

>> ToExpression("2 3", InputForm)
6
         
>> ToExpression("1 + 2 - x \\times 4 \\div 5", TeXForm)
3-4/5*x
```

In `TraditionalForm` a function is called with parentheses and the elementary functions have their lower-case names:

```
>> ToExpression("sin(x)+g(y)", TraditionalForm)
g(y)+Sin(x)
```

The numbers written with `n` digits `1`: [OEIS - A002275](https://oeis.org/A002275)

```
>> Table(ToExpression(StringJoin(ConstantArray("1", n))), {n, 1, 9})
{1,11,111,1111,11111,111111,1111111,11111111,111111111}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ToExpression](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StringFunctions.java#L5342)
