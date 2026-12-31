## HoldCompleteForm

```
HoldCompleteForm(expr)
```

> prints as `expr` without evaluating it. It has the attribute `HoldAllComplete`.

`HoldCompleteForm` has no evaluation of its own.

### Examples

```
>> HoldCompleteForm(1 + 1)
1+1

>> HoldCompleteForm(1 + 1) // InputForm
HoldCompleteForm(1 + 1)
```

### Related terms 
[HoldForm](HoldForm.md), [HoldComplete](HoldComplete.md)
