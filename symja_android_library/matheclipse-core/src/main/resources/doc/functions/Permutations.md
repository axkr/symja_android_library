## Permutations

```
Permutations(list)
```

> gives all possible orderings of the items in `list`.
     
```	 
Permutations(list, n)
```

> gives permutations up to length `n`.
		
```
Permutations(list, {n})
```

> finds a list of all possible permutations containing exactly `n` elements.
	
See 
* [Wikipedia - Permutation](https://en.wikipedia.org/wiki/Permutation)
	 
### Examples

```
>> Permutations({a, b, c})   
{{a,b,c},{a,c,b},{b,a,c},{b,c,a},{c,a,b},{c,b,a}}  

>> Permutations({1, 2, 3}, 2)
{{},{1},{2},{3},{1,2},{1,3},{2,1},{2,3},{3,1},{3,2}}

>> Permutations({a, b, c}, {2})  
{{a,b},{a,c},{b,a},{b,c},{c,a},{c,b}}
```

The permutations of the numbers from `1` to `n`, written as decimal numbers: [OEIS - A030299](https://oeis.org/A030299)

```
>> Flatten(Table(Map(FromDigits, Permutations(Range(n))), {n, 1, 4}))
{1,12,21,123,132,213,231,312,321,1234,1243,1324,1342,1423,1432,2134,2143,2314,
2341,2413,2431,3124,3142,3214,3241,3412,3421,4123,4132,4213,4231,4312,4321}
```

### Related terms 
[Cycles](Cycles.md), [FindPermutation](FindPermutation.md), [PermutationCycles](PermutationCycles.md), [PermutationCyclesQ](PermutationCyclesQ.md), [PermutationList](PermutationList.md), [PermutationListQ](PermutationListQ.md), [PermutationReplace](PermutationReplace.md)






### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Permutations](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/Permutations.java#L18) 
