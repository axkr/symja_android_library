## Condition

```
Condition(pattern, expr)
```

or

```
pattern /; expr
```

> places an additional constraint on `pattern` that only allows it to match if `expr` evaluates to `True`.
   
### Examples

The controlling expression of a `Condition` can use variables from the pattern:

```
>> f(3) /. f(x_) /; x>0 -> t
t
	 
>> f(-3) /. f(x_) /; x>0 -> t
f(-3)
```

A condition inside a larger pattern sees only the variables of its own pattern: in `{x_, y_ /; y>x}` the `x` of the test is the symbol `x`. Put the condition around the whole pattern, `{x_, y_} /; y>x`, to compare both elements.

`Condition` can be used in an assignment:

```
>> f(x_) := p(x) /; x>0
>> f(3)
p(3)

>> f(-3)
f(-3)
```

The number of steps of the `3*n + 1` problem until `1` is reached; each condition selects one of the two rules: [OEIS - A006577](https://oeis.org/A006577)

```
>> c(1) = 0; c(n_) := 1 + c(n/2) /; EvenQ(n); c(n_) := 1 + c(3*n + 1) /; OddQ(n); Map(c, Range(16))
{0,1,7,2,5,8,16,3,19,6,14,9,9,17,17,4}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Condition](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/Programming.java#L776)
