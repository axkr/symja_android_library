## Label

```
Label(tag)
```

> marks a position in a `CompoundExpression` which `Goto(tag)` continues from.

`Label` has no evaluation of its own.

### Examples

```
>> Module({s = {}, j = 0}, Label(a); j++; AppendTo(s, j); If(j < 3, Goto(a)); s)
{1,2,3}
```

### Related terms 
[Goto](Goto.md), [CompoundExpression](CompoundExpression.md)
