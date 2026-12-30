## AssessmentFunction

```
AssessmentFunction(key)[answer]
```

> assesses `answer` against `key` and gives an `AssessmentResultObject`.

- A `key` which isn't a list of rules is the one correct answer, with score `1`. Every other answer scores `0`.
- `{answer1 -> s1, answer2 -> s2, ...}` gives each listed answer its score: `True` counts `1`, `False` counts `0`, a number counts itself. An answer which isn't listed scores `0`.

An answer with a positive score is correct. A numeric key is compared by value, so `17.` and `34/2` are correct for the key `17`. An answer which isn't numeric prints `AssessmentFunction::invans` and scores `0`. Other keys are compared structurally.

### Examples

```
>> f = AssessmentFunction(17); {f(17)["Score"], f(18)["Score"], f(34/2)["AnswerCorrect"]}
{1,0,True}

>> g = AssessmentFunction({"x" -> 3, "y" -> 1}); {g("x")["Score"], g("y")["AnswerCorrect"], g("y")["MaxScore"]}
{3,True,3}
```

### Related terms
[AssessmentResultObject](AssessmentResultObject.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of AssessmentFunction](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/AssessmentFunctions.java#L46)
