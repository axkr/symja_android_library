## Threaded

```
Threaded(list)
```

> is combined with the last axes of the other list arguments of a listable function, instead of the first axis.

`Threaded` has no evaluation of its own.

### Examples

```
>> {{1, 2}, {3, 4}} + Threaded({10, 20})
{{11,22},{13,24}}

>> {{1, 2}, {3, 4}} + {10, 20}
{{11,12},{23,24}}

>> Threaded({1, 2}) + 5
Threaded({6,7})
```

### Related terms 
[Listable](Listable.md), [Thread](Thread.md)
