package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** <code>Tabular</code>, <code>ToTabular</code>, <code>ColumnKeys</code> and parts of a table. */
public class TabularTest extends ExprEvaluatorTestCase {

  private static final String TABLE = "tb = Tabular({{4, \"p\"}, {5, \"q\"}, {6, \"r\"}}, {\"n\", \"s\"});";

  @Test
  public void testConstruction() {
    check("ToTabular({<|\"n\" -> 4, \"s\" -> \"p\"|>, <|\"n\" -> 5, \"s\" -> \"q\"|>})", //
        "Tabular(<|n->{4,5},s->{p,q}|>)");
    check("Normal(ToTabular({{4, \"p\"}, {5, \"q\"}}, \"Rows\", \"ColumnKeys\" -> {\"n\", \"s\"}))", //
        "{<|n->4,s->p|>,<|n->5,s->q|>}");
    check("ToTabular({{4, 5}, {\"p\", \"q\"}}, \"Columns\", \"ColumnKeys\" -> {\"n\", \"s\"})", //
        "Tabular(<|n->{4,5},s->{p,q}|>)");
    check("ToTabular(<|\"n\" -> {4, 5}, \"s\" -> {\"p\", \"q\"}|>)", //
        "Tabular(<|n->{4,5},s->{p,q}|>)");
    // a key missing in a row
    check("Tabular({<|\"n\" -> 4|>, <|\"s\" -> \"q\"|>})", //
        "Tabular(<|n->{4,Missing(NotAvailable)},s->{Missing(NotAvailable),q}|>)");
    // a shorter column is filled up with Missing("NotAvailable")
    check("ToTabular(<|\"n\" -> {4, 5}, \"s\" -> {\"p\"}|>, \"Columns\")", //
        "Tabular(<|n->{4,5},s->{p,Missing(NotAvailable)}|>)");
    check("ToTabular({{4, 5}, {\"p\"}}, \"Columns\", \"ColumnKeys\" -> {\"n\", \"s\"})", //
        "Tabular(<|n->{4,5},s->{p,Missing(NotAvailable)}|>)");
    // columns after the last key get the keys "Column<j>"
    check("Tabular({{4, 5}}, {\"n\"})", //
        "Tabular(<|n->{4},Column2->{5}|>)");
    // keys after the last column are left out
    check("Normal(Tabular({{4}}, {\"n\", \"s\"}))", //
        "{<|n->4|>}");
    // rows of different lengths
    check("Tabular({{4, 5, 6}, {7}}, {\"n\", \"s\"})", //
        "Failure(TabularRowList,{MessageParameters->{{{4,5,6},{7}}},MessageTemplate:>Tabular::rlist})");
    check("Tabular({{4}, <|\"n\" -> 5|>})[[1]]", //
        "TabularRowList");
    check("Tabular(Tabular({{4}}, {\"n\"}))", //
        "Tabular(<|n->{4}|>)");
  }

  @Test
  public void testWithoutKeys() {
    check("tk = Tabular({{4, \"p\"}, {5, \"q\"}}); {Head(tk), ColumnKeys(tk), Dimensions(tk), Normal(tk)}", //
        "{Tabular,None,{2,2},{{4,p},{5,q}}}");
    check("tk = ToTabular({{4, \"p\"}, {5, \"q\"}}, \"Rows\"); {ColumnKeys(tk), tk[[2]], tk[[All, 2]]}", //
        "{None,TabularRow({5,q}),TabularColumn({p,q})}");
    check("tk = ToTabular({{4, 5}, {\"p\", \"q\"}}, \"Columns\"); {Normal(tk[[All, {2}]]), Normal(tk[[1]])}", //
        "{{{p},{q}},{4,p}}");
  }

  @Test
  public void testMeasures() {
    check(TABLE + "{Head(tb), Dimensions(tb), Length(tb), ColumnKeys(tb), Dimensions(tb, 1)}", //
        "{Tabular,{3,2},3,{n,s},{3}}");
    check("Dimensions(Tabular(<||>))", //
        "{0,0}");
    // the key columns of a table
    check(TABLE + "Keys(tb)", //
        "None");
    check(TABLE + "Normal(tb)", //
        "{<|n->4,s->p|>,<|n->5,s->q|>,<|n->6,s->r|>}");
  }

  @Test
  public void testParts() {
    check(TABLE + "{tb[[2]], tb[[All, 2]], tb[[-1, \"s\"]], tb[All, \"n\"], tb[[0]]}", //
        "{TabularRow(<|n->5,s->q|>),TabularColumn({p,q,r}),r,TabularColumn({4,5,6}),Tabular}");
    check(TABLE + "{tb[[2 ;; 3]], tb[[{1, 3}, {\"s\"}]], tb[[1, {\"s\", \"n\"}]]}", //
        "{Tabular(<|n->{5,6},s->{q,r}|>),Tabular(<|s->{p,r}|>),TabularRow(<|s->p,n->4|>)}");
    check(TABLE + "{Normal(tb[[1]]), Normal(tb[[All, \"n\"]])}", //
        "{<|n->4,s->p|>,{4,5,6}}");
    check("tc = Tabular({{{7, 8}}}, {\"v\"}); tc[[1, \"v\", 2]]", //
        "8");
    // a part which does not exist stays unevaluated
    check(TABLE + "tb[[7]]", //
        "Tabular(<|n->{4,5,6},s->{p,q,r}|>)[[7]]");
    check(TABLE + "tb[[All, \"w\"]]", //
        "Tabular(<|n->{4,5,6},s->{p,q,r}|>)[[All,w]]");
  }
}
