package org.matheclipse.bio.expression.data;

import java.io.Externalizable;
import java.io.IOException;
import java.io.InvalidObjectException;
import java.io.ObjectInput;
import java.io.ObjectOutput;
import java.nio.charset.StandardCharsets;
import org.matheclipse.bio.builtin.BioMoleculeFunctions;
import org.matheclipse.bio.structure.Structure;
import org.matheclipse.bio.structure.StructureReader;
import org.matheclipse.bio.structure.StructureWriter;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.DataExpr;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/** A biomolecule with the positions of its atoms, the value of <code>BioMolecule(...)</code>. */
public class BioMoleculeExpr extends DataExpr<Structure> implements Externalizable {

  private static final long serialVersionUID = -3829013394586122731L;

  public static BioMoleculeExpr newInstance(Structure structure) {
    return new BioMoleculeExpr(structure);
  }

  /** Only for {@link Externalizable}. */
  public BioMoleculeExpr() {
    super(S.BioMolecule, null);
  }

  private BioMoleculeExpr(Structure structure) {
    super(S.BioMolecule, structure);
  }

  @Override
  public IExpr copy() {
    return new BioMoleculeExpr(fData);
  }

  /**
   * <code>biomolecule["property"]</code>. A part <code>biomolecule[&lt;|"Chains" -&gt; ...|&gt;]</code>
   * stays unevaluated, it is an argument of <code>BioMolecule</code> and
   * <code>BioMoleculeValue</code>.
   */
  @Override
  public @AllowNIL IExpr evaluateHead(IAST ast, EvalEngine engine) {
    return ast.isAST1() && ast.arg1().isString()
        ? BioMoleculeFunctions.property(fData, F.assoc(), ast.arg1().toString(), engine)
        : F.NIL;
  }

  /** By the name, and then by the structure in the mmCIF format. */
  @Override
  public int compareTo(IExpr expr) {
    if (this == expr) {
      return 0;
    }
    if (expr instanceof BioMoleculeExpr) {
      Structure other = ((BioMoleculeExpr) expr).fData;
      int byName = fData.name.compareTo(other.name);
      return byName != 0 ? byName
          : StructureWriter.toMMCIF(fData).compareTo(StructureWriter.toMMCIF(other));
    }
    return super.compareTo(expr);
  }

  /** <code>BioMolecule["..."]</code> with the structure in the mmCIF format. */
  @Override
  public IAST fullForm() {
    return F.unaryAST1(S.BioMolecule, F.stringx(StructureWriter.toMMCIF(fData)));
  }

  @Override
  public IAST normal(boolean nilIfUnevaluated) {
    return fullForm();
  }

  @Override
  public String toString() {
    Structure.Model model = fData.models.get(0);
    return "BioMolecule[Name: " + fData.name + ", Chains: " + model.chains.size() + ", Atoms: "
        + model.atomCount() + "]";
  }

  @Override
  public void readExternal(ObjectInput in) throws IOException {
    byte[] text = new byte[in.readInt()];
    in.readFully(text);
    fData = StructureReader.parseMMCIF(new String(text, StandardCharsets.UTF_8));
    if (fData == null) {
      throw new InvalidObjectException("BioMolecule without atoms");
    }
  }

  /** The structure in the mmCIF format; its text can be too long for a string of the stream. */
  @Override
  public void writeExternal(ObjectOutput out) throws IOException {
    byte[] text = StructureWriter.toMMCIF(fData).getBytes(StandardCharsets.UTF_8);
    out.writeInt(text.length);
    out.write(text);
  }
}
