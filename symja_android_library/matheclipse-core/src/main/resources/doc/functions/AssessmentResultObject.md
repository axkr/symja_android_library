## AssessmentResultObject

```
AssessmentResultObject(<|...|>)
```

> is the result of an `AssessmentFunction`, with the score and the details of the assessment.

```
AssessmentResultObject(<|...|>)["prop"]
```

> gives the property `"prop"`: `"Score"`, `"MaxScore"`, `"MinScore"`, `"AnswerCorrect"`, `"GivenAnswer"`, `"Explanation"`, `"Timestamp"`, `"AssessmentSettings"`, `MetaInformation` or `"AnswerComparisonMethod"`. `"Properties"` gives the list of them, and any other name gives `Missing("NotAvailable")`.

### Examples

```
>> r = AssessmentFunction({"red" -> True, "blue" -> False})["blue"]; {r["Score"], r["AnswerCorrect"], r["GivenAnswer"]}
{0,False,blue}
```

### Related terms
[AssessmentFunction](AssessmentFunction.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of AssessmentResultObject](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/AssessmentFunctions.java#L170)
