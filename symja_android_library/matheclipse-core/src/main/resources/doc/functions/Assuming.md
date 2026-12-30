## Assuming

```
Assuming(assumption, expression)
```

> evaluate the `expression` with the assumptions joined to the `$Assumptions` which already hold.

`assumption` can be a list of assumptions. Inside of `Assuming` the value of `$Assumptions` is the conjunction of all assumptions, the ones of the innermost `Assuming` first.

### Examples

```
>> Assuming(x>0, Simplify(Sqrt(x^2)))
x

>> Assuming(x>0, Assuming(y<0, Simplify(Sqrt(x^2*y^2))))
-x*y

>> Assuming(x>0, Assuming({y<0,z>1}, $Assumptions))
y<0&&z>1&&x>0
```

The assumptions which are given as an argument of `Simplify` or `Refine` hold together with them:

```
>> Assuming(x>0, Refine(Sqrt(x^2*y^2), y>0))
x*y
```


### Related terms 
[$Assumptions]($Assumptions.md) 

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Assuming](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/AssumptionFunctions.java#L156)
