## PlanarGraphQ

```
PlanarGraphQ(g)
```

> tests whether a graph is planar, which means that it can be drawn in the plane without crossing edges.

See
* [Wikipedia - Planar graph](https://en.wikipedia.org/wiki/Planar_graph) 

### Examples

```
>> PlanarGraphQ(CycleGraph(4)) 
True

>> PlanarGraphQ(CompleteGraph(5)) 
False

>> PlanarGraphQ(CompleteGraph(4)) 
True

>> PlanarGraphQ("abc") 
False
```







### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of PlanarGraphQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/builtin/GraphFunctions.java#L4640) 
