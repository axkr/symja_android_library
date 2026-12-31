## PlayRange

```
PlayRange -> {amin, amax}
```

> is an option of `ListPlay` and `Play`: the range of amplitudes that is scaled to `-1 ... 1`, its middle to `0`. `ListPlay` clips the samples beyond it to `-1 ... 0.99999`; `Play` does not clip. A range of no width is widened by `1` on both sides.

```
PlayRange -> All
```

> scales the range of the samples of each channel.

An invalid value prints the message `ListPlay::playr` or `Play::playr` and leaves the call unevaluated.

```
PlayRange -> Automatic
```

> is the default. It leaves the far outliers of each channel out of the range, so that a single spike does not push the rest of the signal towards silence. The body of the samples lies between their quantiles `0.175` and `0.825`; a side whose samples run more than `2.5` body spans past the body is cut `1.5` body spans past it. `ListPlay` then clips the outliers, `Play` keeps them beyond `-1 ... 1`.

`PlayRange` has no evaluation of its own.

### Examples

```
>> ListPlay({1,3,-1,7}, PlayRange -> {-1,3})[[1,1]]
{0.0,0.99999,-1.0,0.99999}

>> d = Append(Table(Cos(k/3.0), {k, 0, 60}), 40.0); s = ListPlay(d)[[1, 1]]; {Min(s), Max(s), Max(Most(s)), Min(Most(s))}
{-1.0,0.99999,-0.116667,-1.0}

>> Options(ListPlay)
{Epilog->{},PlayRange->Automatic,Prolog->{},SampleRate->8000}
```

### Related terms
[ListPlay](ListPlay.md), [Play](Play.md), [Sound](Sound.md)
