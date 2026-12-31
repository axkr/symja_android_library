## PolygonalNumber

```
PolygonalNumber(nPoints)
```

> returns the triangular number for `nPoints`.

```
PolygonalNumber(rSides, nPoints)
```

> returns the polygonal number for `nPoints` and `rSides`.
 
See:
* [Wikipedia - Polygonal number](https://en.wikipedia.org/wiki/Polygonal_number)

### Examples

```
>> Table(PolygonalNumber(r, 3), {r, 1, 5}) 
{0,3,6,9,12}

>> PolygonalNumber(4,-2) 
4

>> PolygonalNumber(-3,-2)
-17
```

The triangular numbers: [OEIS - A000217](https://oeis.org/A000217)

```
>> Table(PolygonalNumber(n), {n, 0, 20})
{0,1,3,6,10,15,21,28,36,45,55,66,78,91,105,120,136,153,171,190,210}
```

The pentagonal numbers: [OEIS - A000326](https://oeis.org/A000326)

```
>> Table(PolygonalNumber(5, n), {n, 0, 16})
{0,1,5,12,22,35,51,70,92,117,145,176,210,247,287,330,376}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of PolygonalNumber](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/Combinatoric.java#L1236) 
