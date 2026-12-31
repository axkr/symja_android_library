## RandomTime

```
RandomTime()
RandomTime(time)
RandomTime({time1, time2})
RandomTime(spec, n)
```

> gives a random `TimeObject`: of the whole day, of the period the time `time` denotes, or from the start of `time1` to the end of `time2`. With `n` a list of `n` times is returned. The option `DateGranularity -> "Minute"` (or `"Hour"`, `"Second"`) gives times of that granularity.

### Examples

```
>> SeedRandom(5); RandomTime({TimeObject({8, 0}), TimeObject({8, 59})}, 2, DateGranularity -> "Minute")
{TimeObject({8,43},Minute),TimeObject({8,5},Minute)}
```

### Related terms 
[RandomDate](RandomDate.md), [TimeObject](TimeObject.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of RandomTime](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/DateTimeFunctions.java#L1692)
