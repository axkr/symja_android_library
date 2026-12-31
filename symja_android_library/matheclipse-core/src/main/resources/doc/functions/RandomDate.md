## RandomDate

```
RandomDate()
RandomDate(date)
RandomDate({date1, date2})
RandomDate(spec, n)
RandomDate(spec, {n1, n2, ...})
```

> gives a random date: of the current year, of the period the `DateObject` `date` denotes, or from the start of `date1` to the end of `date2`. Any other first argument gives the message `RandomDate::nvintv`. With `n` a list of `n` dates is returned. The option `DateGranularity -> "Day"` (or `"Year"`, `"Month"`, `"Hour"`, ...) gives dates of that granularity.

### Examples

```
>> SeedRandom(5); RandomDate({DateObject({2023, 1, 1}), DateObject({2023, 1, 10})}, 3, DateGranularity -> "Day")
{DateObject({2023,1,8},Day),DateObject({2023,1,1},Day),DateObject({2023,1,5},Day)}
```

### Related terms 
[RandomTime](RandomTime.md), [DateObject](DateObject.md), [RandomReal](RandomReal.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of RandomDate](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/DateTimeFunctions.java#L1654)
