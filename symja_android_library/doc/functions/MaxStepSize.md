## MaxStepSize

```
MaxStepSize -> d
```

> is an option of `NDSolve` and `NDSolveValue`: the largest step the integration takes.

`MaxStepSize` has no evaluation of its own.

### Examples

```
>> NDSolveValue({y'(x) == -y(x), y(0) == 1}, y(1), {x, 0, 1}, MaxStepSize -> 0.01)
0.367879
```

### Related terms 
[NDSolve](NDSolve.md), `NDSolveValue`
