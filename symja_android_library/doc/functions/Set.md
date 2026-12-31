## Set

```
Set(expr, value)

expr = value
```

> evaluates `value` and assigns it to `expr`.

```
{s1, s2, s3} = {v1, v2, v3}
```

> sets multiple symbols `(s1, s2, ...)` to the corresponding values `(v1, v2, ...)`. The value has to be a list of the same length, otherwise nothing is assigned. A sublist which does not fit its value is reported on its own; the other elements are still assigned.

### Examples

`Set` can be used to give a symbol a value: 

```   
>> a = 3    
3  
 
>> a      
3
```
 
You can set multiple values at once using lists: 
   
```
>> {a, b, c} = {10, 2, 3}    
{10,2,3}    
 
>> {a, b, {c, {d}}} = {1, 2, {{c1, c2}, {a}}} 
{1,2,{{c1,c2},{10}}}

>> d    
10    
```

`Set` evaluates its right-hand side immediately and assigns it to the left-hand side: 
  
``` 
>> a    
1    

>> x = a    
1    

>> a = 2    
2    

>> x    
1    
```

'Set' always returns the right-hand side, which you can again use in an assignment: 
   
```
>> a = b = c = 2    
2

>> a == b == c == 2    
True    
```

'Set' supports assignments to parts:
    
```
>> A = {{1, 2}, {3, 4}}    
{{1,2},{3,4}}

>> A[[1, 2]] = 5    
5    

>> A    
{{1,5}, {3,4}}    

>> A[[;;, 2]] = {6, 7}    
{6,7}    

>> A    
{{1,6},{3,7}} 
```
 
Set a submatrix: 

```   
>> B = {{1, 2, 3}, {4, 5, 6}, {7, 8, 9}}    
{{1,2,3},{4,5,6},{7,8,9}}

>> B[[1;;2, 2;;-1]] = {{t, u}, {y, z}}   
{{t,u},{y,z}}

>> B    
{{1, t, u}, {4, y, z}, {7, 8, 9}}    
```

Without a value, or with several ones, the value is the `Sequence` of them. This is what `x = o` comes to for a pattern variable `o___` which matched no element or several ones:

```
>> f(o___) := (n = o; {n})
>> {f(), f(4, 5)}
{{},{4,5}}
```

The Hofstadter Q-sequence. `q(n_) := q(n) = ...` stores every value, so no value is computed twice: [OEIS - A005185](https://oeis.org/A005185)

```
>> q(1) = q(2) = 1; q(n_) := q(n) = q(n - q(n - 1)) + q(n - q(n - 2)); Table(q(k), {k, 1, 18})
{1,1,2,3,3,4,5,5,6,6,6,8,8,8,10,9,10,11}
```

### Related terms 
[SetDelayed](SetDelayed.md), [TagSet](TagSet.md), [TagSetDelayed](TagSetDelayed.md) 

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Set](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/PatternMatching.java#L2741)
