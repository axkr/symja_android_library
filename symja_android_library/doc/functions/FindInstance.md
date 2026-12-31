## FindInstance 

```
FindInstance(equations, vars)
```

> attempts to find one solution which solves the `equations` for the variables `vars`.

```
FindInstance(equations, vars, Reals)
```

> gives a solution with real values only, or `{}` if there is none. Every variable gets a value.

```
FindInstance(equations, vars, domain, n)
```

> attempts to find `n` different solutions in the `domain`; the `domain` can be omitted.

### Examples

```
>> FindInstance({x^2==4,x+y^2==6}, {x,y})
{{x->-2,y->-2*Sqrt(2)}}

>> FindInstance(x+y==5, {x,y}, Reals)
{{x->0,y->5}}

>> FindInstance(x^2==-9, x, Reals)
{}
```

Solutions of a Pell equation with inequalities:

```
>> FindInstance(x^2-61*y^2==1 && y>0, {x,y}, Integers)
{{x->1766319049,y->226153980}}
```

### Option

```
FindInstance(..., Method -> "ORTools")
```

> searches the instances over the `Integers` with the CP-SAT solver of OR-Tools in place of choco-solver. It needs the module `matheclipse-or-tools`; without it the default method is used.

### Related terms 
[Solve](Solve.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of FindInstance](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/FindInstance.java#L48)
