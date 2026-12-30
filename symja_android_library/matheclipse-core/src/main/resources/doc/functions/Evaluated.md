## Evaluated

```
Evaluated -> True
```

> is an option of `Plot` which evaluates the function with its variable left free before it is sampled.

`Plot` holds its arguments and puts numbers in for the variable; an expression like `D(f, x)` needs the symbolic variable and only plots with `Evaluated -> True`.

`Evaluated` has no evaluation of its own.

### Examples

```
>> Plot(D(Sin(x)^2, x), {x, 0, 3}, Evaluated -> True)
```

### Related terms 
[Plot](Plot.md), [Evaluate](Evaluate.md)
