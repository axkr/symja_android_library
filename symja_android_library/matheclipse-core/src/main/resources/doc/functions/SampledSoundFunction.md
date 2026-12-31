## SampledSoundFunction

```
SampledSoundFunction(f, n, r)
```

> is a sound primitive of the `n` samples `f(1), f(2), ..., f(n)` at the sample rate `r`.

`SampledSoundFunction` has no evaluation of its own.

### Examples

```
>> AudioLength(Audio(Sound(SampledSoundFunction(Cos(#)&,50,1000))))
Quantity(50,"Samples")
```

### Related terms
[Sound](Sound.md)
