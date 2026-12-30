## SequenceAlignment

```
SequenceAlignment(s1, s2)
```

> aligns two sequences showing matches and differences. The total score of the alignment is as high as possible. Both arguments are strings, lists or biomolecular sequences.

The result is a list of the runs which `s1` and `s2` have in common, and of pairs `{a1, a2}` where they differ: `a1` is the part of `s1` and `a2` the part of `s2`, and an empty part is a gap. For two strings or biomolecular sequences the parts are strings; otherwise they are lists of elements. Among several optimal alignments the one with the earliest gaps is returned.

The elements of a string or a [BioSequence](BioSequence.md) are its characters; a list is aligned element by element. The alignment scores `+1` for two equal elements, `-1` for two different ones and `-1` for each element of a gap. The options are:

* `GapPenalty -> p` - an additional penalty `p` for each gap, so that a gap of `n` elements costs `p + n` (default `0`); `GapPenalty -> {open, extend}` has a penalty `open` for the first element of a gap and `extend` for each further element
* `IgnoreCase -> True` - compare letters ignoring their case (default `False`); the parts are then in lower case
* `SimilarityRules -> "matrix"` - score with a named substitution matrix: `"BLOSUM30"` to `"BLOSUM100"`, `"PAM250"`, `"GONNET250"`, `"IDENTITY"`, `"NUC.4.2"` or `"NUC.4.4"`; the spelling of the name is normalized, so `"NUC44"` works too. A matrix of amino acids also scores the elements of a gap, and only knows letters in upper case; with `IgnoreCase -> True` the letters are converted
* `SimilarityRules -> {{a, b} -> s, ...}` - score `s` for aligning the element `a` with `b`; `a` and `b` may be patterns, as in `{{x_, x_} -> 2, {_, _} -> -1}`. The pair is tried in both orders, and a pair without a rule has the default score. The pair `{a, ""}` scores leaving out `a`, instead of the `-1` for an element of a gap
* `MergeDifferences -> False` - keep replaced elements, elements missing in `s2` and elements missing in `s1` in separate pairs instead of merging adjacent differences into one pair (default `True`)
* `Method -> "Local"` - a local alignment, which aligns only the best matching region; the parts before and after it are given as differences; the default is a global alignment of the whole sequences

The named substitution matrices need the `matheclipse-bio` module, which is based on [BioJava](https://biojava.org).

### Examples

```
>> SequenceAlignment("BANANA", "ANANAS")
{{B,},ANANA,{,S}}

>> SequenceAlignment("abcXdef", "abcYdef")
{abc,{X,Y},def}

>> SequenceAlignment("abcdef", "abef")
{ab,{cd,},ef}

>> SequenceAlignment({1, 2, 3, 4}, {1, 3, 4})
{{1},{{2},{}},{3,4}}
```

Adjacent differences are merged into one pair unless `MergeDifferences -> False`:

```
>> SequenceAlignment("GATTACA", "GCATGCU")
{G,{,C},A,{T,},T,{A,G},C,{A,U}}

>> SequenceAlignment("abxcd", "aycd")
{a,{bx,y},cd}

>> SequenceAlignment("abxcd", "aycd", MergeDifferences -> False)
{a,{b,},{x,y},cd}
```

A global and a local alignment:

```
>> SequenceAlignment("xxABCxx", "yABCy")
{{xx,y},ABC,{xx,y}}

>> SequenceAlignment("xxABCxx", "yABCy", Method -> "Local")
{{xx,y},ABC,{xx,y}}
```

Ignoring the case:

```
>> SequenceAlignment("ABC", "abc")
{{ABC,abc}}

>> SequenceAlignment("ABC", "abc", IgnoreCase -> True)
{abc}
```

### Related terms
[BioSequence](BioSequence.md), [EditDistance](EditDistance.md), [NeedlemanWunschSimilarity](NeedlemanWunschSimilarity.md), [SmithWatermanSimilarity](SmithWatermanSimilarity.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SequenceAlignment](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/AlignmentFunctions.java#L396)
