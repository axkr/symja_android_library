package org.matheclipse.core.interfaces.statistics;

/**
 * A univariate discrete distribution whose values are integers. <code>PDF</code> of a number which
 * is no integer is <code>0</code>, and of a list it is the list of the densities of the elements;
 * a machine number such as <code>2.0</code> counts as an integer.
 */
public interface IIntegerDistribution extends IDiscreteDistribution {
}
