## FiniteGroupCount

```
FiniteGroupCount(order)
```
 

> returns the number of finite groups of order `order`.

See
* [Wikipedia - Finite group](https://en.wikipedia.org/wiki/Finite_group) 

### Examples

The number of groups of the order `n = 1, 2, 3, ...`: [OEIS - A000001](https://oeis.org/A000001)

```
>> Table(FiniteGroupCount(n), {n, 1, 32})
{1,1,1,2,1,2,1,5,2,2,1,5,1,2,1,14,1,5,1,5,2,2,1,15,2,2,5,4,1,4,1,51}
```
