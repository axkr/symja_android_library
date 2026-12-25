package org.matheclipse.compile.typed;

import static org.matheclipse.compile.typed.TypedCompiler.notCompilable;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The arguments of <code>Part</code> behind the list.
 *
 * @param indices the indices, or <code>null</code> if there is a span, a list or <code>All</code>
 * @param source the Java source of the <code>PartSpec</code> objects, separated by commas
 * @param rank the rank of the part
 */
record PartSpecification(List<Operand> indices, String source, int rank) {

  /** The specification of the part <code>part</code> of an array of rank <code>rank</code>. */
  static PartSpecification of(TypedCompiler c, IAST part, int rank) {
    if (part.argSize() - 1 > rank) {
      throw notCompilable(part);
    }
    List<Operand> indices = new ArrayList<>();
    List<String> sources = new ArrayList<>();
    int resultRank = rank;
    boolean isElement = true;
    for (int i = 2; i < part.size(); i++) {
      IExpr spec = part.get(i);
      if (spec == S.All) {
        sources.add("PartSpec.ALL");
        isElement = false;
      } else if (spec.isAST(S.Span)) {
        sources.add(span(c, (IAST) spec));
        isElement = false;
      } else {
        Operand index = c.value(spec);
        if (index.type().isInteger()) {
          index = c.atom(index);
          indices.add(index);
          sources.add("PartSpec.index(" + index.code() + ")");
          resultRank--;
        } else if (index.type().equals(CompiledType.tensor(ElementType.INTEGER, 1))) {
          sources.add("PartSpec.list(" + index.code() + ")");
          isElement = false;
        } else {
          throw notCompilable(part);
        }
      }
    }
    return new PartSpecification(isElement ? indices : null, String.join(", ", sources),
        resultRank);
  }

  /** The source of a <code>PartSpec</code> for <code>from ;; to ;; step</code>. */
  static String span(TypedCompiler c, IAST span) {
    if (span.argSize() < 2 || span.argSize() > 3) {
      throw notCompilable(span);
    }
    String from = span.arg1() == S.All ? "1L" : c.integer(span.arg1()).code();
    String step = span.argSize() == 3 ? c.integer(span.arg3()).code() : "1L";
    if (span.arg2() == S.All) {
      return "PartSpec.spanToEnd(" + from + ", " + step + ")";
    }
    return "PartSpec.span(" + from + ", " + c.integer(span.arg2()).code() + ", " + step + ")";
  }

  /** Whether the part is a single number. */
  boolean isElement() {
    return indices != null && rank == 0;
  }

  /** The source of the zero-based position of the element or item in the array. */
  String position(Operand tensor) {
    List<String> codes = new ArrayList<>();
    for (Operand index : indices) {
      codes.add(index.code());
    }
    String arguments = String.join(", ", codes);
    return tensor.code() + ".index("
        + (codes.size() > 3 ? "new long[] {" + arguments + "}" : arguments) + ")";
  }

  /** The value of the part. */
  Operand read(TypedCompiler c, Operand tensor) {
    if (indices != null) {
      return c.item(tensor, position(tensor), indices.size());
    }
    CompiledType type = tensor.type().withRank(rank);
    return Operand.of(type,
        TypedCompiler.cast(type, "Tensors.part(" + tensor.code() + ", " + source + ")"));
  }
}
