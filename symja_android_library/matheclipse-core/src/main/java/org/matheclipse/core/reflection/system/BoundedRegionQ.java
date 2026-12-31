package org.matheclipse.core.reflection.system;

import org.matheclipse.core.builtin.MeshFunctions;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.util.RegionPrimitives;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;

/**
 * <pre>
 * BoundedRegionQ(region)
 * </pre>
 *
 * <blockquote>
 * <p>
 * returns <code>True</code> if <code>region</code> can be included in a box with finite ranges.
 * </p>
 * </blockquote>
 */
public class BoundedRegionQ extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    IExpr arg1 = RegionPrimitives.normalizedRegion(ast.arg1());
    if (MeshFunctions.isMeshRegion(arg1)) {
      // a mesh region is built from finitely many explicit coordinates
      return S.True;
    }
    IExpr head = arg1.head();
    if (arg1.isAST() && head.isBuiltInSymbol()) {
      switch (((IBuiltInSymbol) head).ordinal()) {
        case ID.HalfLine:
        case ID.InfiniteLine:
        case ID.HalfPlane:
        case ID.InfinitePlane:
        case ID.HalfSpace:
        case ID.FullRegion:
          return S.False;
        case ID.BooleanRegion:
          return RegionQ.isRegion(arg1) ? isBounded((IAST) arg1, engine) : F.NIL;
        case ID.RegionProduct:
          return RegionQ.isRegion(arg1) ? F.booleSymbol(((IAST) arg1)
              .forAll(part -> part.isAST(S.Interval) ? part.isFree(IExpr::isDirectedInfinity, false)
                  : S.BoundedRegionQ.ofQ(engine, part)))
              : F.NIL;
      }
    }
    // every other region primitive is bounded
    return RegionQ.isRegion(arg1) ? S.True : F.NIL;
  }

  /**
   * Whether a <code>BooleanRegion(f, {reg1, reg2, ...})</code> is bounded. Far away a point lies in
   * none of the bounded parts, so the region is bounded if <code>f</code> is <code>False</code>
   * without them. If one of the unbounded parts is left alone or in an <code>Or</code>, the region
   * contains all of it but a bounded set.
   *
   * @return {@link F#NIL} if the unbounded parts decide together
   */
  private static @AllowNIL IExpr isBounded(IAST booleanRegion, EvalEngine engine) {
    final IAST parts = (IAST) booleanRegion.arg2();
    final IASTAppendable far = F.ast(booleanRegion.arg1(), parts.argSize());
    final IASTAppendable unbounded = F.ListAlloc(parts.argSize());
    for (IExpr part : parts) {
      final IExpr bounded = engine.evaluate(F.unaryAST1(S.BoundedRegionQ, part));
      if (bounded.isTrue()) {
        far.append(S.False);
      } else {
        final IExpr member = F.Dummy("part");
        far.append(member);
        if (bounded.isFalse()) {
          unbounded.append(member);
        }
      }
    }
    final IExpr rest = engine.evaluate(far);
    if (rest.isFalse()) {
      return S.True;
    }
    return rest.isTrue() || unbounded.contains(rest)
        || rest.isOr() && ((IAST) rest).exists(x -> unbounded.contains(x)) ? S.False : F.NIL;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_1;
  }
}
