## Interpretation

```
Interpretation(display, expr)
```

> stands for `expr`, which a notebook shows as `display`. It has no evaluation of its own.

### Examples

```
>> Interpretation(shown, 2 + 3)
Interpretation(shown,2+3)

>> Interpretation(shown, 2 + 3) // FullForm
Interpretation(shown, Plus(2, 3))
```

### Related terms 
[HoldForm](HoldForm.md)
