package org.matheclipse.semantic;

import org.eclipse.rdf4j.query.Dataset;
import org.eclipse.rdf4j.query.algebra.ValueExpr;
import org.eclipse.rdf4j.query.algebra.evaluation.EvaluationStrategy;
import org.eclipse.rdf4j.query.algebra.evaluation.QueryValueEvaluationStep;
import org.eclipse.rdf4j.query.algebra.evaluation.TripleSource;
import org.eclipse.rdf4j.query.algebra.evaluation.ValueExprEvaluationException;
import org.eclipse.rdf4j.query.algebra.evaluation.impl.DefaultEvaluationStrategy;
import org.eclipse.rdf4j.query.algebra.evaluation.impl.DefaultEvaluationStrategyFactory;
import org.eclipse.rdf4j.query.algebra.evaluation.impl.EvaluationStatistics;
import org.eclipse.rdf4j.query.algebra.evaluation.impl.QueryEvaluationContext;

/**
 * RDF4J computes the constant parts of a query before it looks for solutions, and an error in one
 * of them, for example <code>1/0</code>, ends the query. In SPARQL such an error only leaves the
 * variable of a solution unbound, so it is thrown when the part is needed.
 */
final class LateErrorStrategyFactory extends DefaultEvaluationStrategyFactory {

  private static final class Strategy extends DefaultEvaluationStrategy {

    Strategy(TripleSource source, Dataset dataset, LateErrorStrategyFactory factory,
        EvaluationStatistics statistics) {
      super(source, dataset, factory.getFederatedServiceResolver(),
          factory.getQuerySolutionCacheThreshold(), statistics, factory.isTrackResultSize());
    }

    @Override
    public QueryValueEvaluationStep precompile(ValueExpr expr, QueryEvaluationContext context) {
      try {
        return super.precompile(expr, context);
      } catch (ValueExprEvaluationException ex) {
        return bindings -> {
          throw new ValueExprEvaluationException(ex.getMessage(), ex);
        };
      }
    }
  }

  @Override
  public EvaluationStrategy createEvaluationStrategy(Dataset dataset, TripleSource source,
      EvaluationStatistics statistics) {
    Strategy strategy = new Strategy(source, dataset, this, statistics);
    getOptimizerPipeline().ifPresent(strategy::setOptimizerPipeline);
    return strategy;
  }
}
