## FindLinearRecurrence

```
FindLinearRecurrence(list)
FindLinearRecurrence(list, k)
```

> compute a minimal linear recurrence of order at most `k` which returns list. A recurrence of order `l` must be confirmed by at least one element beyond the `2*l` elements it is fitted to; otherwise the function stays unevaluated.

See
* [Wikipedia - Recurrence relation](https://en.wikipedia.org/wiki/Recurrence_relation)
* [OEIS - Recurrence - Linear recurrences with constant coefficients](http://oeis.org/wiki/Recurrence#Linear_recurrences_with_constant_coefficients)

### Examples
 
```
>> FindLinearRecurrence({1, 2, 4, 7, 28, 128, 582, 2745, 13021, 61699, 292521, 1387138}) 
{5,-2,6,-11}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of FindLinearRecurrence](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L4405)
